package com.dubtonic.app.data.local

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.logging.Level
import java.util.logging.Logger
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.audio.flac.metadatablock.MetadataBlockDataPicture
import org.jaudiotagger.tag.TagOptionSingleton
import org.jaudiotagger.tag.images.Artwork

/** A requested change to a file's embedded cover art. */
data class CoverArtEdit(
    val bytes: ByteArray? = null,
    val mimeType: String = "image/jpeg",
    val width: Int = 0,
    val height: Int = 0,
    val remove: Boolean = false,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CoverArtEdit) return false
        return bytes.contentEquals(other.bytes) &&
            mimeType == other.mimeType &&
            width == other.width &&
            height == other.height &&
            remove == other.remove
    }

    override fun hashCode(): Int {
        var result = bytes?.contentHashCode() ?: 0
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + width
        result = 31 * result + height
        result = 31 * result + remove.hashCode()
        return result
    }
}

/** FLAC/Opus `METADATA_BLOCK_PICTURE` payload, shared by the Opus comment writer. */
object CoverArtPictures {

    fun flacPictureData(
        bytes: ByteArray,
        mimeType: String,
        width: Int,
        height: Int,
        description: String = "",
    ): ByteArray {
        val out = ByteArrayOutputStream(bytes.size + 64)
        writeBeInt(out, PICTURE_TYPE_FRONT_COVER)
        val mime = mimeType.toByteArray(StandardCharsets.US_ASCII)
        writeBeInt(out, mime.size)
        out.write(mime)
        val desc = description.toByteArray(StandardCharsets.UTF_8)
        writeBeInt(out, desc.size)
        out.write(desc)
        writeBeInt(out, width.coerceAtLeast(0))
        writeBeInt(out, height.coerceAtLeast(0))
        writeBeInt(out, COLOR_DEPTH)
        writeBeInt(out, 0)
        writeBeInt(out, bytes.size)
        out.write(bytes)
        return out.toByteArray()
    }

    fun opusPictureComment(
        bytes: ByteArray,
        mimeType: String,
        width: Int,
        height: Int,
    ): String = COMMENT_PREFIX + Base64.getEncoder().encodeToString(
        flacPictureData(bytes, mimeType, width, height),
    )

    fun mimeTypeFor(bytes: ByteArray): String? = when {
        bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte() -> "image/jpeg"

        bytes.size >= 8 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte() -> "image/png"

        bytes.size >= 12 && bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte() -> "image/webp"

        bytes.size >= 6 && bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() -> "image/gif"

        else -> null
    }

    const val COMMENT_PREFIX: String = "METADATA_BLOCK_PICTURE="
    private const val PICTURE_TYPE_FRONT_COVER = 3
    private const val COLOR_DEPTH = 24

    private fun writeBeInt(out: ByteArrayOutputStream, value: Int) {
        out.write((value ushr 24) and 0xFF)
        out.write((value ushr 16) and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write(value and 0xFF)
    }
}

/**
 * Cover-art read/write for the containers jaudiotagger understands (MP3, FLAC, M4A/MP4,
 * Ogg Vorbis, WAV, AIFF, WMA). Android mode avoids the AWT-based artwork classes.
 */
object EmbeddedArtwork {

    fun write(file: File, cover: CoverArtEdit, remove: Boolean) {
        configure()
        val audioFile = AudioFileIO.read(file)
        val tag = audioFile.tagOrCreateAndSetDefault
        runCatching { tag.deleteArtworkField() }
        if (!remove) {
            val bytes = cover.bytes ?: return
            tag.setField(
                PendingArtwork(
                    bytes = bytes,
                    mime = cover.mimeType,
                    widthPx = cover.width,
                    heightPx = cover.height,
                ),
            )
        }
        audioFile.commit()
    }

    fun read(file: File): CoverArtEdit? {
        configure()
        val artwork = AudioFileIO.read(file).tag?.firstArtwork ?: return null
        val bytes = artwork.binaryData ?: return null
        return CoverArtEdit(
            bytes = bytes,
            mimeType = artwork.mimeType?.takeIf { it.isNotBlank() }
                ?: CoverArtPictures.mimeTypeFor(bytes)
                ?: "image/jpeg",
            width = artwork.width,
            height = artwork.height,
        )
    }

    private fun configure() {
        TagOptionSingleton.getInstance().setAndroid(true)
        runCatching { Logger.getLogger("org.jaudiotagger").level = Level.OFF }
    }

    /**
     * jaudiotagger's AndroidArtwork throws from setImageFromData(), which FLAC and Vorbis tag
     * writers call while creating a picture block. This plain value object carries the bytes
     * and dimensions we already decoded, so no AWT or Android image decoding is involved.
     */
    private class PendingArtwork(
        private val bytes: ByteArray,
        private val mime: String,
        private val widthPx: Int,
        private val heightPx: Int,
    ) : Artwork {
        override fun getBinaryData(): ByteArray = bytes
        override fun setBinaryData(binaryData: ByteArray?) = Unit
        override fun getMimeType(): String = mime
        override fun setMimeType(mimeType: String?) = Unit
        override fun getDescription(): String = ""
        override fun setDescription(description: String?) = Unit
        override fun getWidth(): Int = widthPx
        override fun setWidth(width: Int) = Unit
        override fun getHeight(): Int = heightPx
        override fun setHeight(height: Int) = Unit
        override fun getPictureType(): Int = 3
        override fun setPictureType(pictureType: Int) = Unit
        override fun isLinked(): Boolean = false
        override fun setLinked(linked: Boolean) = Unit
        override fun getImageUrl(): String? = null
        override fun setImageUrl(imageUrl: String?) = Unit
        override fun setImageFromData(): Boolean = true
        override fun getImage(): Any? = null
        override fun setFromFile(file: java.io.File?) = Unit
        override fun setFromMetadataBlockDataPicture(picture: MetadataBlockDataPicture?) = Unit
    }
}

/**
 * Reads and rewrites the OpusTags comment header of an `.opus` file.
 *
 * FFmpeg's Opus muxer cannot carry an attached-picture stream, so cover art has to live in the
 * OpusTags comment as `METADATA_BLOCK_PICTURE=<base64>`. Replacing that packet changes its
 * length, which means re-paginating the OpusTags pages and renumbering the audio pages after
 * them (with fresh Ogg CRCs). Only the standard layout written by FFmpeg is rewritten; any
 * other page layout returns null/false and the caller leaves the tags as they are.
 */
object OggOpusArtwork {

    /** Existing `METADATA_BLOCK_PICTURE=` comment strings from the file, if any. */
    fun pictureComments(file: File): List<String> = runCatching {
        val bytes = file.readBytes()
        val tags = locateTags(bytes) ?: return emptyList()
        val parsed = parseTagsPacket(tags.packet) ?: return emptyList()
        parsed.comments.filter { it.startsWith(CoverArtPictures.COMMENT_PREFIX, ignoreCase = true) }
    }.getOrDefault(emptyList())

    /**
     * Replaces all picture comments with [pictureComment] (or removes them when null).
     * Returns false when the file layout is not one this writer understands.
     */
    fun writePictureComment(file: File, pictureComment: String?): Boolean = runCatching {
        val bytes = file.readBytes()
        val tags = locateTags(bytes) ?: return false
        val parsed = parseTagsPacket(tags.packet) ?: return false
        val comments = parsed.comments
            .filterNot { it.startsWith(CoverArtPictures.COMMENT_PREFIX, ignoreCase = true) }
            .toMutableList()
        if (pictureComment != null) comments.add(pictureComment)
        val newPacket = buildTagsPacket(parsed.vendor, comments)
        val pages = paginate(newPacket, tags.serial, tags.firstSeq)
        val delta = pages.size - tags.pageCount

        val updated = ByteArrayOutputStream(bytes.size + newPacket.size)
        updated.write(bytes, 0, tags.startOffset)
        pages.forEach { updated.write(it) }
        var offset = tags.endOffset
        while (offset < bytes.size) {
            val page = readPage(bytes, offset) ?: return false
            val raw = bytes.copyOfRange(offset, offset + page.length)
            writeLeInt(raw, 18, page.sequence + delta)
            for (i in 22..25) raw[i] = 0
            writeLeInt(raw, 22, oggCrc(raw))
            updated.write(raw)
            offset += page.length
        }

        val temp = File(file.parentFile, file.name + ".ogg-tmp")
        temp.writeBytes(updated.toByteArray())
        if (!temp.renameTo(file)) {
            file.writeBytes(updated.toByteArray())
            temp.delete()
        }
        true
    }.getOrDefault(false)

    private data class OggPage(
        val offset: Int,
        val length: Int,
        val flags: Int,
        val granule: Long,
        val serial: Int,
        val sequence: Int,
        val segmentCount: Int,
        val payloadOffset: Int,
    )

    private data class LocatedTags(
        val packet: ByteArray,
        val startOffset: Int,
        val endOffset: Int,
        val pageCount: Int,
        val firstSeq: Int,
        val serial: Int,
    )

    private data class ParsedTags(
        val vendor: String,
        val comments: List<String>,
    )

    private fun locateTags(bytes: ByteArray): LocatedTags? {
        val first = readPage(bytes, 0) ?: return null
        val headLength = first.offset + first.length
        if (headLength >= bytes.size) return null
        val packet = ByteArrayOutputStream()
        var offset = headLength
        val startOffset = headLength
        var pageCount = 0
        var firstSeq = -1
        var serial = 0
        while (offset < bytes.size) {
            val page = readPage(bytes, offset) ?: return null
            if (firstSeq < 0) {
                firstSeq = page.sequence
                serial = page.serial
            }
            pageCount++
            var cursor = page.payloadOffset
            var completed = false
            for (i in 0 until page.segmentCount) {
                val length = bytes[page.offset + 27 + i].toInt() and 0xFF
                packet.write(bytes, cursor, length)
                cursor += length
                if (length < 255) {
                    completed = true
                    break
                }
            }
            val pageEnd = page.offset + page.length
            if (completed) {
                // Audio packets sharing the OpusTags page are rare; leave those files untouched.
                if (cursor != pageEnd) return null
                return LocatedTags(
                    packet = packet.toByteArray(),
                    startOffset = startOffset,
                    endOffset = pageEnd,
                    pageCount = pageCount,
                    firstSeq = firstSeq,
                    serial = serial,
                )
            }
            offset = pageEnd
        }
        return null
    }

    private fun readPage(bytes: ByteArray, offset: Int): OggPage? {
        if (offset + 27 > bytes.size) return null
        if (bytes[offset] != 'O'.code.toByte() || bytes[offset + 1] != 'g'.code.toByte() ||
            bytes[offset + 2] != 'g'.code.toByte() || bytes[offset + 3] != 'S'.code.toByte()
        ) {
            return null
        }
        val segments = bytes[offset + 26].toInt() and 0xFF
        if (offset + 27 + segments > bytes.size) return null
        var payload = 0
        for (i in 0 until segments) payload += bytes[offset + 27 + i].toInt() and 0xFF
        val length = 27 + segments + payload
        if (offset + length > bytes.size) return null
        return OggPage(
            offset = offset,
            length = length,
            flags = bytes[offset + 5].toInt() and 0xFF,
            granule = readLeLong(bytes, offset + 6),
            serial = readLeInt(bytes, offset + 14),
            sequence = readLeInt(bytes, offset + 18),
            segmentCount = segments,
            payloadOffset = offset + 27 + segments,
        )
    }

    private fun parseTagsPacket(packet: ByteArray): ParsedTags? {
        if (packet.size < 16) return null
        val magic = String(packet, 0, 8, StandardCharsets.US_ASCII)
        if (magic != "OpusTags") return null
        var pos = 8
        val vendorLen = readLeInt(packet, pos)
        pos += 4
        if (vendorLen < 0 || pos + vendorLen > packet.size) return null
        val vendor = String(packet, pos, vendorLen, StandardCharsets.UTF_8)
        pos += vendorLen
        if (pos + 4 > packet.size) return null
        val count = readLeInt(packet, pos)
        pos += 4
        if (count < 0 || count > 100_000) return null
        val comments = ArrayList<String>(count)
        for (i in 0 until count) {
            if (pos + 4 > packet.size) return null
            val len = readLeInt(packet, pos)
            pos += 4
            if (len < 0 || pos + len > packet.size) return null
            comments.add(String(packet, pos, len, StandardCharsets.UTF_8))
            pos += len
        }
        return ParsedTags(vendor, comments)
    }

    private fun buildTagsPacket(vendor: String, comments: List<String>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("OpusTags".toByteArray(StandardCharsets.US_ASCII))
        val vendorBytes = vendor.toByteArray(StandardCharsets.UTF_8)
        writeLeInt(out, vendorBytes.size)
        out.write(vendorBytes)
        writeLeInt(out, comments.size)
        for (comment in comments) {
            val bytes = comment.toByteArray(StandardCharsets.UTF_8)
            writeLeInt(out, bytes.size)
            out.write(bytes)
        }
        return out.toByteArray()
    }

    /** Splits one packet into Ogg pages, with at most 255 lacing segments per page. */
    private fun paginate(packet: ByteArray, serial: Int, firstSeq: Int): List<ByteArray> {
        val segments = ArrayList<Int>(packet.size / 255 + 2)
        var remaining = packet.size
        while (remaining >= 255) {
            segments.add(255)
            remaining -= 255
        }
        segments.add(remaining)
        val pages = ArrayList<ByteArray>()
        var segmentIndex = 0
        var dataOffset = 0
        while (segmentIndex < segments.size) {
            val count = minOf(255, segments.size - segmentIndex)
            var payloadSize = 0
            for (i in 0 until count) payloadSize += segments[segmentIndex + i]
            val page = ByteArray(27 + count + payloadSize)
            page[0] = 'O'.code.toByte()
            page[1] = 'g'.code.toByte()
            page[2] = 'g'.code.toByte()
            page[3] = 'S'.code.toByte()
            page[4] = 0
            val isFirst = pages.isEmpty()
            val isLast = segmentIndex + count >= segments.size
            page[5] = if (isFirst) 0 else 1
            writeLeLong(page, 6, if (isLast) 0L else -1L)
            writeLeInt(page, 14, serial)
            writeLeInt(page, 18, firstSeq + pages.size)
            page[26] = count.toByte()
            for (i in 0 until count) page[27 + i] = segments[segmentIndex + i].toByte()
            System.arraycopy(packet, dataOffset, page, 27 + count, payloadSize)
            dataOffset += payloadSize
            writeLeInt(page, 22, oggCrc(page))
            pages.add(page)
            segmentIndex += count
        }
        return pages
    }

    private val crcTable = IntArray(256).also { table ->
        for (i in 0 until 256) {
            var value = i shl 24
            repeat(8) {
                value = if (value and 0x80000000.toInt() != 0) {
                    (value shl 1) xor 0x04C11DB7
                } else {
                    value shl 1
                }
            }
            table[i] = value
        }
    }

    private fun oggCrc(bytes: ByteArray): Int {
        var crc = 0
        for (byte in bytes) {
            crc = (crc shl 8) xor crcTable[((crc ushr 24) xor (byte.toInt() and 0xFF)) and 0xFF]
        }
        return crc
    }

    private fun readLeInt(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)

    private fun readLeLong(bytes: ByteArray, offset: Int): Long =
        (0 until 8).fold(0L) { acc, index ->
            acc or ((bytes[offset + index].toLong() and 0xFF) shl (8 * index))
        }

    private fun writeLeInt(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = value.toByte()
        bytes[offset + 1] = (value ushr 8).toByte()
        bytes[offset + 2] = (value ushr 16).toByte()
        bytes[offset + 3] = (value ushr 24).toByte()
    }

    private fun writeLeInt(out: ByteArrayOutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write((value ushr 16) and 0xFF)
        out.write((value ushr 24) and 0xFF)
    }

    private fun writeLeLong(bytes: ByteArray, offset: Int, value: Long) {
        for (index in 0 until 8) {
            bytes[offset + index] = (value ushr (8 * index)).toByte()
        }
    }
}
