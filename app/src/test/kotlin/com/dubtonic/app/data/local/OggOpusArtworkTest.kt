package com.dubtonic.app.data.local

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class OggOpusArtworkTest {

    @Test
    fun rewritesMultiPageOpusTagsAndKeepsStreamReadable() {
        val ffmpeg = findOnPath("ffmpeg")
        assumeTrue("ffmpeg not available for Opus fixture", ffmpeg != null)
        val ffmpegBin = ffmpeg ?: return
        val dir = Files.createTempDirectory("opus-art").toFile()
        try {
            val source = File(dir, "sample.opus")
            val create = ProcessBuilder(
                ffmpegBin.absolutePath,
                "-hide_banner", "-loglevel", "error", "-y",
                "-f", "lavfi", "-i", "sine=frequency=440:duration=1",
                "-c:a", "libopus", "-b:a", "64k", "-metadata", "title=Old Title",
                source.absolutePath,
            ).redirectErrorStream(true).start()
            val createLog = create.inputStream.bufferedReader().readText()
            assertEquals(createLog, 0, create.waitFor())

            val cover = File(dir, "cover.jpg")
            val makeCover = ProcessBuilder(
                ffmpegBin.absolutePath,
                "-hide_banner", "-loglevel", "error", "-y",
                "-f", "lavfi", "-i", "testsrc2=size=1200x1200:rate=1",
                "-frames:v", "1", "-q:v", "2", cover.absolutePath,
            ).redirectErrorStream(true).start()
            val coverLog = makeCover.inputStream.bufferedReader().readText()
            assertEquals(coverLog, 0, makeCover.waitFor())
            val image = cover.readBytes()
            assertTrue("fixture image should span multiple Ogg pages", image.size > 40_000)

            val comment = CoverArtPictures.opusPictureComment(image, "image/jpeg", 1200, 1200)
            assertTrue(OggOpusArtwork.writePictureComment(source, comment))
            assertEquals(listOf(comment), OggOpusArtwork.pictureComments(source))

            // A second rewrite (e.g. changing the picture or tags) must also leave a valid stream.
            val replacement = CoverArtPictures.opusPictureComment(image, "image/jpeg", 1000, 1000)
            assertTrue(OggOpusArtwork.writePictureComment(source, replacement))
            assertEquals(listOf(replacement), OggOpusArtwork.pictureComments(source))

            val decode = ProcessBuilder(
                ffmpegBin.absolutePath,
                "-hide_banner", "-v", "error", "-i", source.absolutePath,
                "-f", "null", "-",
            ).redirectErrorStream(true).start()
            val decodeLog = decode.inputStream.bufferedReader().readText()
            assertEquals(decodeLog, 0, decode.waitFor())

            // Removing the art drops the picture comment and keeps the stream valid.
            assertTrue(OggOpusArtwork.writePictureComment(source, null))
            assertTrue(OggOpusArtwork.pictureComments(source).isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun findOnPath(name: String): File? =
        System.getenv("PATH").orEmpty().split(File.pathSeparator)
            .map { File(it, name) }
            .firstOrNull { it.canExecute() }
}
