package com.dubtonic.app.data.local

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class EmbeddedArtworkTest {

    @Test
    fun replacesAndRemovesCoverArtAcrossCommonContainers() {
        val ffmpeg = findOnPath("ffmpeg")
        assumeTrue("ffmpeg not available for fixtures", ffmpeg != null)
        val ffmpegBin = ffmpeg ?: return
        val dir = Files.createTempDirectory("cover-art").toFile()
        try {
            val cover = File(dir, "cover.jpg")
            val makeCover = ProcessBuilder(
                ffmpegBin.absolutePath,
                "-hide_banner", "-loglevel", "error", "-y",
                "-f", "lavfi", "-i", "testsrc2=size=320x320:rate=1",
                "-frames:v", "1", "-q:v", "3", cover.absolutePath,
            ).redirectErrorStream(true).start()
            val coverLog = makeCover.inputStream.bufferedReader().readText()
            assertEquals(coverLog, 0, makeCover.waitFor())
            val image = cover.readBytes()
            val edit = CoverArtEdit(image, "image/jpeg", 320, 320)

            val formats = listOf(
                Triple("mp3", listOf("-c:a", "libmp3lame", "-b:a", "96k"), "mp3"),
                Triple("flac", listOf("-c:a", "flac"), "flac"),
                Triple("m4a", listOf("-c:a", "aac", "-b:a", "96k"), "ipod"),
                Triple("ogg", listOf("-c:a", "libvorbis", "-q:a", "3"), "ogg"),
            )
            for ((extension, codecArgs, muxer) in formats) {
                val file = File(dir, "sample.$extension")
                val command = mutableListOf(
                    ffmpegBin.absolutePath,
                    "-hide_banner", "-loglevel", "error", "-y",
                    "-f", "lavfi", "-i", "sine=frequency=440:duration=1",
                )
                command += codecArgs
                command += listOf(
                    "-metadata", "title=Original",
                    "-f", muxer,
                    file.absolutePath,
                )
                val create = ProcessBuilder(command).redirectErrorStream(true).start()
                val log = create.inputStream.bufferedReader().readText()
                assertEquals("$extension create: $log", 0, create.waitFor())

                EmbeddedArtwork.write(file, edit, remove = false)
                val read = EmbeddedArtwork.read(file)
                assertTrue("$extension cover missing", read != null)
                assertTrue("$extension cover bytes differ", read!!.bytes!!.contentEquals(image))
                assertEquals("$extension mime", "image/jpeg", read.mimeType)

                val decode = ProcessBuilder(
                    ffmpegBin.absolutePath, "-hide_banner", "-v", "error",
                    "-i", file.absolutePath, "-f", "null", "-",
                ).redirectErrorStream(true).start()
                val decodeLog = decode.inputStream.bufferedReader().readText()
                assertEquals("$extension decode: $decodeLog", 0, decode.waitFor())

                EmbeddedArtwork.write(file, edit, remove = true)
                assertNull("$extension cover still present", EmbeddedArtwork.read(file))
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun findOnPath(name: String): File? =
        System.getenv("PATH").orEmpty().split(File.pathSeparator)
            .map { File(it, name) }
            .firstOrNull { it.canExecute() }
}
