package com.dubtonic.app.domain.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadAudioSettingsTest {

    @Test
    fun `source rate is preserved as a choice`() {
        assertEquals(0, DownloadAudioSettings.coerceSampleRate(AudioCodec.OPUS, 0))
        assertEquals(0, DownloadAudioSettings.coerceSampleRate(AudioCodec.FLAC, 0))
    }

    @Test
    fun `lossy encoders get a rate they can actually encode`() {
        // Opus has no 44.1 kHz mode; LAME stops at 48 kHz; AAC stops at 96 kHz.
        assertEquals(48_000, DownloadAudioSettings.coerceSampleRate(AudioCodec.OPUS, 44_100))
        assertEquals(48_000, DownloadAudioSettings.coerceSampleRate(AudioCodec.MP3, 96_000))
        assertEquals(96_000, DownloadAudioSettings.coerceSampleRate(AudioCodec.AAC, 192_000))
        assertEquals(192_000, DownloadAudioSettings.coerceSampleRate(AudioCodec.FLAC, 192_000))
    }

    @Test
    fun `chips only contain rates the codec supports`() {
        val opus = DownloadAudioSettings.sampleRateChips(AudioCodec.OPUS)
        assertTrue(48_000 in opus)
        assertFalse(44_100 in opus)
        assertFalse(96_000 in opus)

        val mp3 = DownloadAudioSettings.sampleRateChips(AudioCodec.MP3)
        assertTrue(44_100 in mp3)
        assertFalse(96_000 in mp3)
    }

    @Test
    fun `labels read like audio players do`() {
        assertEquals("Source", DownloadAudioSettings.sampleRateLabel(0))
        assertEquals("44.1 kHz", DownloadAudioSettings.sampleRateLabel(44_100))
        assertEquals("22.05 kHz", DownloadAudioSettings.sampleRateLabel(22_050))
        assertEquals("48 kHz", DownloadAudioSettings.sampleRateLabel(48_000))
    }

    @Test
    fun `bit depth follows what the codec can really write`() {
        assertEquals(listOf(16, 24), DownloadAudioSettings.supportedBitDepths(AudioCodec.FLAC))
        assertEquals(listOf(16, 24, 32), DownloadAudioSettings.supportedBitDepths(AudioCodec.WAV))
        assertTrue(DownloadAudioSettings.supportedBitDepths(AudioCodec.MP3).isEmpty())

        // FLAC tops out at 24-bit; WAV is the 32-bit path.
        assertEquals(24, DownloadAudioSettings.coerceBitDepth(AudioCodec.FLAC, 32))
        assertEquals(32, DownloadAudioSettings.coerceBitDepth(AudioCodec.WAV, 32))
        assertEquals(0, DownloadAudioSettings.coerceBitDepth(AudioCodec.AAC, 24))
        assertEquals(0, DownloadAudioSettings.coerceBitDepth(AudioCodec.WAV, 0))
    }

    @Test
    fun `source bit depth is kept only when the codec supports it`() {
        val flac = DownloadAudioSettings(codec = AudioCodec.FLAC, bitDepth = 0)
        assertEquals(24, flac.targetBitDepth(24))
        assertEquals(16, flac.targetBitDepth(16))
        assertEquals(24, flac.targetBitDepth(32))

        val wav = DownloadAudioSettings(codec = AudioCodec.WAV, bitDepth = 0)
        assertEquals(32, wav.targetBitDepth(32))
        assertEquals(null, DownloadAudioSettings(codec = AudioCodec.OPUS).targetBitDepth(24))
    }
}
