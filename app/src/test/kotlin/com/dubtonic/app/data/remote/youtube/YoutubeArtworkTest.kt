package com.dubtonic.app.data.remote.youtube

import org.junit.Assert.assertEquals
import org.junit.Test

class YoutubeArtworkTest {

    @Test
    fun upgradesGoogleThumbnailSizeOptions() {
        val url = "https://lh3.googleusercontent.com/abc123=w544-h544-l90-rj"
        assertEquals(
            "https://lh3.googleusercontent.com/abc123=w1080-h1080-l90-rj",
            YoutubeArtwork.highRes(url),
        )
    }

    @Test
    fun upgradesSmallInnerTubeThumbnail() {
        val url = "https://lh3.googleusercontent.com/abc123=w60-h60-l90-rj"
        assertEquals(
            "https://lh3.googleusercontent.com/abc123=w1080-h1080-l90-rj",
            YoutubeArtwork.highRes(url),
        )
    }

    @Test
    fun appendsOptionsWhenGoogleUrlHasNone() {
        assertEquals(
            "https://yt3.googleusercontent.com/artist=w1080-h1080-l90-rj",
            YoutubeArtwork.highRes("https://yt3.googleusercontent.com/artist"),
        )
    }

    @Test
    fun preservesQueryString() {
        assertEquals(
            "https://lh3.googleusercontent.com/abc=w1080-h1080-l90-rj?foo=1",
            YoutubeArtwork.highRes("https://lh3.googleusercontent.com/abc=s1080?foo=1"),
        )
    }

    @Test
    fun leavesNonYoutubeArtworkUntouched() {
        val mb = "https://coverartarchive.org/release-group/123/front-1200"
        val itunes = "https://is1-ssl.mzstatic.com/image/thumb/a/1000x1000bb.jpg"
        val local = "file:///data/user/0/app/files/art.jpg"
        assertEquals(mb, YoutubeArtwork.highRes(mb))
        assertEquals(itunes, YoutubeArtwork.highRes(itunes))
        assertEquals(local, YoutubeArtwork.highRes(local))
    }
}
