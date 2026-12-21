package com.dubtonic.app.domain.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioCodecBitrateTest {

    @Test
    fun `lossless codecs take no bitrate cap`() {
        assertEquals(0, AudioCodec.FLAC.coerceBitrate(320))
        assertEquals(0, AudioCodec.WAV.coerceBitrate(320))
        assertEquals(0, AudioCodec.ORIGINAL.coerceBitrate(320))
    }

    @Test
    fun `lossy codecs clamp to their own band`() {
        assertEquals(192, AudioCodec.OPUS.coerceBitrate(320))
        assertEquals(32, AudioCodec.OPUS.coerceBitrate(8))
        assertEquals(320, AudioCodec.MP3.coerceBitrate(500))
        assertEquals(64, AudioCodec.AAC.coerceBitrate(1))
    }
}
