package com.hdrstudio.app.image

import java.io.File
import java.io.RandomAccessFile

/**
 * A deliberately small JPEG structure reader.
 *
 * It walks markers, records APPn payloads and follows the concatenated JPEG images
 * used by Ultra HDR (the SDR primary followed by the gain map image). No image
 * pixels are decoded here, which makes inspection cheap and safe to run on the
 * main thread's background worker.
 */
fun ByteArray.startsWithBytes(prefix: ByteArray): Boolean {
    if (size < prefix.size) return false
    for (i in prefix.indices) if (this[i] != prefix[i]) return false
    return true
}

data class JpegSegment(val marker: Int, val payload: ByteArray) {
    fun startsWith(prefix: ByteArray): Boolean {
        if (payload.size < prefix.size) return false
        for (i in prefix.indices) if (payload[i] != prefix[i]) return false
        return true
    }

    fun startsWithAscii(prefix: String): Boolean = startsWith(prefix.toByteArray(Charsets.US_ASCII))
}

data class JpegImage(
    val startOffset: Long,
    val endOffset: Long,
    val width: Int?,
    val height: Int?,
    val segments: List<JpegSegment>,
)

data class JpegScanResult(
    val images: List<JpegImage>,
    val fileLength: Long,
)

object JpegScanner {
    private const val MAX_IMAGES = 8
    private const val MAX_APP_PAYLOAD = 1_100_000

    fun scan(file: File): JpegScanResult? {
        if (!file.isFile || file.length() < 4) return null
        RandomAccessFile(file, "r").use { raf ->
            if (raf.readUnsignedByte() != 0xFF || raf.readUnsignedByte() != 0xD8) return null
            val images = ArrayList<JpegImage>()
            var offset = 0L
            val length = raf.length()
            while (images.size < MAX_IMAGES && offset + 2 <= length) {
                raf.seek(offset)
                if (raf.readUnsignedByte() != 0xFF || raf.readUnsignedByte() != 0xD8) break
                val image = parseImage(raf, offset, length) ?: break
                images += image
                offset = image.endOffset
                while (offset < length) {
                    raf.seek(offset)
                    val b = raf.read()
                    if (b == 0xFF) break
                    offset++
                }
            }
            if (images.isEmpty()) return null
            return JpegScanResult(images, length)
        }
    }

    private fun parseImage(raf: RandomAccessFile, start: Long, fileLength: Long): JpegImage? {
        var pos = start + 2
        var width: Int? = null
        var height: Int? = null
        val segments = ArrayList<JpegSegment>()

        while (pos < fileLength) {
            // Markers are byte-aligned and begin with 0xFF. Skip fill bytes.
            raf.seek(pos)
            var b = raf.read()
            if (b == -1) return null
            while (b != 0xFF) {
                b = raf.read()
                if (b == -1) return null
                pos++
            }
            pos++
            var marker = raf.read()
            while (marker == 0xFF) {
                pos++
                marker = raf.read()
            }
            if (marker == -1) return null
            pos += 1

            when {
                marker == 0xD9 -> return JpegImage(start, pos, width, height, segments)
                marker == 0xD8 || marker == 0x01 || marker in 0xD0..0xD7 -> Unit
                else -> {
                    if (pos + 2 > fileLength) return null
                    raf.seek(pos)
                    val segLen = raf.readUnsignedShort()
                    pos += 2
                    if (segLen < 2) return null
                    val payloadLen = segLen - 2
                    if (pos + payloadLen > fileLength) return null

                    if (marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC) {
                        if (payloadLen >= 5) {
                            raf.seek(pos)
                            raf.readUnsignedByte() // precision
                            height = raf.readUnsignedShort()
                            width = raf.readUnsignedShort()
                        }
                    }

                    if (marker in 0xE0..0xEF && payloadLen in 0..MAX_APP_PAYLOAD) {
                        raf.seek(pos)
                        val payload = ByteArray(payloadLen)
                        raf.readFully(payload)
                        segments += JpegSegment(marker, payload)
                    }

                    pos += payloadLen

                    if (marker == 0xDA) {
                        // Entropy-coded data. Walk markers until EOI; a new SOS is legal
                        // in progressive JPEGs, so continue scanning after each segment.
                        val end = scanEntropy(raf, pos, fileLength) ?: return null
                        return JpegImage(start, end, width, height, segments)
                    }
                }
            }
        }
        return null
    }

    /** Returns the offset just after EOI. */
    private fun scanEntropy(raf: RandomAccessFile, start: Long, fileLength: Long): Long? {
        var pos = start
        while (pos + 1 < fileLength) {
            raf.seek(pos)
            val b = raf.read()
            if (b == -1) return null
            if (b != 0xFF) {
                pos++
                continue
            }
            var next = raf.read()
            while (next == 0xFF) {
                pos++
                next = raf.read()
            }
            if (next == -1) return null
            when {
                next == 0x00 -> pos += 2 // byte stuffing
                next in 0xD0..0xD7 -> pos += 2 // restart markers
                next == 0xD9 -> return pos + 2 // EOI
                next == 0xD8 -> {
                    // A stray SOI inside entropy data is not valid; stop here.
                    return null
                }
                next == 0xDA -> {
                    // Another scan header, read its length and keep going.
                    val lenPos = pos + 2
                    if (lenPos + 2 > fileLength) return null
                    raf.seek(lenPos)
                    val len = raf.readUnsignedShort()
                    pos = lenPos + len
                }
                else -> {
                    // Header segment inserted between scans.
                    val lenPos = pos + 2
                    if (lenPos + 2 > fileLength) return null
                    raf.seek(lenPos)
                    val len = raf.readUnsignedShort()
                    if (len < 2) return null
                    pos = lenPos + len
                }
            }
        }
        return null
    }
}

object JpegMarkers {
    const val SOF_MARKER = 0xC0
    const val SOS = 0xDA

    val XMP_NAMESPACE = "http://ns.adobe.com/xap/1.0/\u0000".toByteArray(Charsets.US_ASCII)
    val XMP_EXTENSION_NAMESPACE = "http://ns.adobe.com/xmp/extension/\u0000".toByteArray(Charsets.US_ASCII)
    val EXIF_NAMESPACE = "Exif\u0000\u0000".toByteArray(Charsets.US_ASCII)
    val ICC_NAMESPACE = "ICC_PROFILE\u0000".toByteArray(Charsets.US_ASCII)
    val PHOTOSHOP_NAMESPACE = "Photoshop 3.0\u0000".toByteArray(Charsets.US_ASCII)
    val MPF_NAMESPACE = "MPF\u0000".toByteArray(Charsets.US_ASCII)
    val ISO_NAMESPACE = "urn:iso:std:iso:ts:21496:-1\u0000".toByteArray(Charsets.US_ASCII)

    fun isApp(marker: Int): Boolean = marker in 0xE0..0xEF
}

data class MpfInfo(val imageCount: Int, val entries: List<MpfEntry>)
data class MpfEntry(val attributes: Long, val size: Long, val offset: Long)

object MpfParser {
    /** Parses the MP Index IFD from an APP2 "MPF\0" payload. */
    fun parse(payload: ByteArray): MpfInfo? {
        if (payload.size < 16) return null
        if (!payload.startsWithBytes(JpegMarkers.MPF_NAMESPACE)) return null
        var base = 4
        val isLittle = payload[base] == 'I'.code.toByte() && payload[base + 1] == 'I'.code.toByte()
        val isBig = payload[base] == 'M'.code.toByte() && payload[base + 1] == 'M'.code.toByte()
        if (!isLittle && !isBig) return null
        fun u16(off: Int): Int {
            if (off + 2 > payload.size) return 0
            val a = payload[off].toInt() and 0xFF
            val b = payload[off + 1].toInt() and 0xFF
            return if (isLittle) a or (b shl 8) else (a shl 8) or b
        }
        fun u32(off: Int): Long {
            if (off + 4 > payload.size) return 0L
            val b = ByteArray(4)
            System.arraycopy(payload, off, b, 0, 4)
            return if (isLittle) {
                (b[0].toLong() and 0xFF) or ((b[1].toLong() and 0xFF) shl 8) or
                    ((b[2].toLong() and 0xFF) shl 16) or ((b[3].toLong() and 0xFF) shl 24)
            } else {
                ((b[0].toLong() and 0xFF) shl 24) or ((b[1].toLong() and 0xFF) shl 16) or
                    ((b[2].toLong() and 0xFF) shl 8) or (b[3].toLong() and 0xFF)
            }
        }
        if (u16(base + 2) != 42) return null
        val ifdOffset = u32(base + 4).toInt()
        val ifd = base + ifdOffset
        if (ifd + 2 > payload.size) return null
        val count = u16(ifd)
        var imageCount = 0
        var entriesCount = 0
        var entriesOffset = -1
        for (i in 0 until count) {
            val e = ifd + 2 + i * 12
            if (e + 12 > payload.size) break
            val tag = u16(e)
            val type = u16(e + 2)
            val num = u32(e + 4)
            if (tag == 0xB001) {
                imageCount = if (type == 4 || type == 3) u32(e + 8).toInt() else u16(e + 8)
            } else if (tag == 0xB002) {
                entriesCount = num.toInt()
                entriesOffset = if (entriesCount * 16 <= 4) e + 8 else base + u32(e + 8).toInt()
            }
        }
        if (imageCount <= 0) imageCount = if (entriesCount > 0) entriesCount else 0
        val entries = ArrayList<MpfEntry>()
        if (entriesOffset >= 0) {
            for (i in 0 until entriesCount) {
                val e = entriesOffset + i * 16
                if (e + 16 > payload.size) break
                // MP Entry is always big-endian per MPF, independent of the TIFF header.
                fun be32(off: Int): Long =
                    ((payload[off].toLong() and 0xFF) shl 24) or
                        ((payload[off + 1].toLong() and 0xFF) shl 16) or
                        ((payload[off + 2].toLong() and 0xFF) shl 8) or
                        (payload[off + 3].toLong() and 0xFF)
                entries += MpfEntry(
                    attributes = ((payload[e].toLong() and 0xFF) shl 24) or
                        ((payload[e + 1].toLong() and 0xFF) shl 16) or
                        ((payload[e + 2].toLong() and 0xFF) shl 8) or
                        (payload[e + 3].toLong() and 0xFF),
                    size = be32(e + 4),
                    offset = be32(e + 8),
                )
            }
        }
        return MpfInfo(imageCount, entries)
    }
}

object JpegMetadataExtractor {
    fun appSegments(image: JpegImage, marker: Int): List<JpegSegment> =
        image.segments.filter { it.marker == marker }

    fun primaryXmp(image: JpegImage): String? {
        val seg = appSegments(image, 0xE1).firstOrNull { it.startsWith(JpegMarkers.XMP_NAMESPACE) } ?: return null
        return String(seg.payload, JpegMarkers.XMP_NAMESPACE.size, seg.payload.size - JpegMarkers.XMP_NAMESPACE.size, Charsets.UTF_8)
    }

    fun secondXmp(image: JpegImage): String? = primaryXmp(image)

    fun hasExif(image: JpegImage): Boolean =
        appSegments(image, 0xE1).any { it.startsWith(JpegMarkers.EXIF_NAMESPACE) }

    fun hasIptc(image: JpegImage): Boolean =
        appSegments(image, 0xED).any { it.startsWith(JpegMarkers.PHOTOSHOP_NAMESPACE) }

    fun iccBytes(image: JpegImage): ByteArray? {
        val parts = appSegments(image, 0xE2)
            .filter { it.startsWith(JpegMarkers.ICC_NAMESPACE) && it.payload.size >= 14 }
            .sortedBy { it.payload[12].toInt() and 0xFF }
        if (parts.isEmpty()) return null
        val out = java.io.ByteArrayOutputStream()
        for (p in parts) {
            val start = 14
            out.write(p.payload, start, p.payload.size - start)
        }
        return out.toByteArray().takeIf { it.isNotEmpty() }
    }

    fun hasIsoPrimary(image: JpegImage): Boolean =
        appSegments(image, 0xE2).any {
            it.startsWith(JpegMarkers.ISO_NAMESPACE) && it.payload.size >= JpegMarkers.ISO_NAMESPACE.size + 2
        }

    fun isoSecondaryPayload(image: JpegImage): ByteArray? {
        val seg = appSegments(image, 0xE2).firstOrNull {
            it.startsWith(JpegMarkers.ISO_NAMESPACE) && it.payload.size > JpegMarkers.ISO_NAMESPACE.size + 4
        } ?: return null
        return seg.payload.copyOfRange(JpegMarkers.ISO_NAMESPACE.size, seg.payload.size)
    }

    fun mpf(image: JpegImage): ByteArray? =
        appSegments(image, 0xE2).firstOrNull { it.startsWith(JpegMarkers.MPF_NAMESPACE) }?.payload
}
