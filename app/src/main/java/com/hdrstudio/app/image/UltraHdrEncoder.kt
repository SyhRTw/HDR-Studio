package com.hdrstudio.app.image

import android.graphics.Bitmap
import com.hdrstudio.app.model.EffectiveHdrTags
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

data class EncodeRequest(
    val base: Bitmap,
    val gainMap: Bitmap,
    val tags: EffectiveHdrTags,
    val quality: Int,
    val iccBytes: ByteArray?,
    val exifPayload: ByteArray?,
    val iptcPayload: ByteArray?,
    val sourceXmp: String?,
    val preserveXmp: Boolean,
)

data class EncodedUltraHdr(
    val bytes: ByteArray,
    val xmpPreserved: Boolean,
)

/**
 * Builds an Ultra HDR (JPEG_R) file from a base SDR JPEG and a JPEG gain map.
 *
 * Layout produced (matching the public Ultra HDR v1.0 specification):
 *   [primary JPEG: SOI, APP0, EXIF, XMP(GContainer), ICC, IPTC, ISO, ..., MPF, SOS..EOI]
 *   [gain map JPEG: SOI, XMP(hdrgm), ISO 21496-1, ...gain-map scan...EOI]
 *
 * The secondary image is appended directly after the primary EOI and is indexed
 * in both MPF and GContainer XMP. ISO 21496-1 metadata is included as well so
 * Android 15+ and other ISO-aware readers can use the same gain map.
 */
object UltraHdrEncoder {
    private const val MAX_APP_PAYLOAD = 65533
    private const val MPF_PAYLOAD_SIZE = 86
    private const val MPF_SEGMENT_SIZE = 2 + 2 + MPF_PAYLOAD_SIZE
    private val XMP_APP1_NAMESPACE = "http://ns.adobe.com/xap/1.0/\u0000".toByteArray(Charsets.US_ASCII)

    fun encode(request: EncodeRequest): EncodedUltraHdr {
        val baseJpeg = compressJpeg(request.base, request.quality.coerceIn(50, 100))
        val gainQuality = min(95, max(60, request.quality - 2))
        val gainJpeg = compressJpeg(request.gainMap, gainQuality)
        return assembleJpegs(
            baseJpeg = baseJpeg,
            gainJpeg = gainJpeg,
            tags = request.tags,
            iccBytes = request.iccBytes,
            exifPayload = request.exifPayload,
            iptcPayload = request.iptcPayload,
            sourceXmp = request.sourceXmp,
            preserveXmp = request.preserveXmp,
        )
    }

    /**
     * Pure byte-level assembly. Kept internal so unit tests can verify the
     * container with synthetic JPEG inputs (no Android Bitmap required).
     */
    internal fun assembleJpegs(
        baseJpeg: ByteArray,
        gainJpeg: ByteArray,
        tags: EffectiveHdrTags,
        iccBytes: ByteArray?,
        exifPayload: ByteArray?,
        iptcPayload: ByteArray?,
        sourceXmp: String?,
        preserveXmp: Boolean,
    ): EncodedUltraHdr {
        val secondaryXmpPayload = xmpApp1Payload(XmpWriter.secondary(tags))
        val isoSecondary = app2(
            JpegMarkers.ISO_NAMESPACE,
            IsoGainMapCodec.secondaryPayload(tags),
        )
        val secondary = ByteArrayOutputStream().apply {
            write(0xFF); write(0xD8)
            write(secondaryXmpPayload)
            write(isoSecondary)
            write(gainJpeg, 2, gainJpeg.size - 2)
        }.toByteArray()

        var preservedRdf: String? = null
        var preservedNs: String? = null
        var xmpPreserved = false
        if (preserveXmp && sourceXmp != null) {
            preservedRdf = XmpSanitizer.preservedRdf(sourceXmp)
            preservedNs = XmpSanitizer.extraNamespaces(sourceXmp)
            if (preservedRdf != null) xmpPreserved = true
        }
        var primaryXmpXml = XmpWriter.primary(secondary.size, tags, preservedRdf, preservedNs)
        if (XMP_APP1_NAMESPACE.size + primaryXmpXml.toByteArray(Charsets.UTF_8).size > MAX_APP_PAYLOAD && xmpPreserved) {
            // Preserving an oversized XMP packet would break the JPEG segment limit.
            preservedRdf = null
            xmpPreserved = false
            primaryXmpXml = XmpWriter.primary(secondary.size, tags, null, null)
        }
        val primaryXmpPayload = xmpApp1Payload(primaryXmpXml)

        val parts = splitBaseJpeg(baseJpeg)
        val metadata = ByteArrayOutputStream()
        exifPayload?.takeIf { it.isNotEmpty() }?.let { metadata.write(app1(it)) }
        metadata.write(primaryXmpPayload)
        if (iccBytes != null) iccSegments(iccBytes).forEach { metadata.write(it) }
        iptcPayload?.takeIf { it.isNotEmpty() }?.let { metadata.write(app13(it)) }
        metadata.write(
            app2(
                JpegMarkers.ISO_NAMESPACE,
                IsoGainMapCodec.primaryVersionPayload,
            )
        )

        val primaryWithoutMpf = ByteArrayOutputStream().apply {
            write(0xFF); write(0xD8)
            // Keep JFIF first, then metadata, then the quantization/frame/huffman tables.
            parts.jfif.forEach { write(it) }
            write(metadata.toByteArray())
            parts.headerNonApp.forEach { write(it) }
            write(parts.restFromSos)
        }.toByteArray()

        val mpfStart = primaryWithoutMpf.size - parts.restFromSos.size
        val primarySize = primaryWithoutMpf.size + MPF_SEGMENT_SIZE
        val secondaryOffset = primarySize - mpfStart - 8
        val mpfPayload = buildMpfPayload(primarySize, secondary.size, secondaryOffset)
        val mpfSegment = segment(0xE2, mpfPayload)

        val out = ByteArrayOutputStream(primarySize + secondary.size)
        out.write(primaryWithoutMpf, 0, mpfStart)
        out.write(mpfSegment)
        out.write(primaryWithoutMpf, mpfStart, primaryWithoutMpf.size - mpfStart)
        out.write(secondary)
        return EncodedUltraHdr(out.toByteArray(), xmpPreserved)
    }

    private data class BaseParts(
        val jfif: List<ByteArray>,
        val headerNonApp: List<ByteArray>,
        val restFromSos: ByteArray,
    )

    /** Low-level JPEG segment walk used only on bytes produced by Bitmap.compress. */
    private fun splitBaseJpeg(jpeg: ByteArray): BaseParts {
        require(jpeg.size > 4 && jpeg[0] == 0xFF.toByte() && jpeg[1] == 0xD8.toByte()) { "基础 JPEG 无效" }
        val jfif = ArrayList<ByteArray>()
        val header = ArrayList<ByteArray>()
        var pos = 2
        var sosPos = -1
        while (pos + 3 < jpeg.size) {
            if (jpeg[pos] != 0xFF.toByte()) { pos++; continue }
            var markerPos = pos
            while (pos + 1 < jpeg.size && jpeg[pos + 1] == 0xFF.toByte()) pos++
            val marker = jpeg[pos + 1].toInt() and 0xFF
            if (marker == 0xD9) break
            if (marker == 0xDA) { sosPos = markerPos; break }
            if (marker == 0x01 || marker in 0xD0..0xD7) { pos += 2; continue }
            if (pos + 4 > jpeg.size) break
            val len = ((jpeg[pos + 2].toInt() and 0xFF) shl 8) or (jpeg[pos + 3].toInt() and 0xFF)
            if (len < 2 || pos + 2 + len > jpeg.size) break
            val seg = jpeg.copyOfRange(pos, pos + 2 + len)
            when {
                marker == 0xE0 -> jfif += seg
                marker in 0xE1..0xEF -> Unit // metadata is rebuilt from the app's own settings
                marker == 0xFE -> Unit // drop old comments; they may describe the original image
                else -> header += seg
            }
            pos += 2 + len
        }
        require(sosPos >= 0) { "基础 JPEG 缺少 SOS" }
        return BaseParts(jfif, header, jpeg.copyOfRange(sosPos, jpeg.size))
    }

    private fun xmpApp1Payload(xml: String): ByteArray {
        val xmlBytes = xml.toByteArray(Charsets.UTF_8)
        val payload = ByteArray(XMP_APP1_NAMESPACE.size + xmlBytes.size)
        System.arraycopy(XMP_APP1_NAMESPACE, 0, payload, 0, XMP_APP1_NAMESPACE.size)
        System.arraycopy(xmlBytes, 0, payload, XMP_APP1_NAMESPACE.size, xmlBytes.size)
        require(payload.size <= MAX_APP_PAYLOAD) { "XMP 元数据过大" }
        return segment(0xE1, payload)
    }

    private fun app1(payload: ByteArray): ByteArray {
        require(payload.size <= MAX_APP_PAYLOAD) { "APP1 元数据过大" }
        return segment(0xE1, payload)
    }

    private fun app2(namespace: ByteArray, payload: ByteArray): ByteArray {
        val full = ByteArray(namespace.size + payload.size)
        System.arraycopy(namespace, 0, full, 0, namespace.size)
        System.arraycopy(payload, 0, full, namespace.size, payload.size)
        return segment(0xE2, full)
    }

    private fun app13(payload: ByteArray): ByteArray {
        require(payload.size <= MAX_APP_PAYLOAD) { "IPTC 元数据过大" }
        return segment(0xED, payload)
    }

    private fun segment(marker: Int, payload: ByteArray): ByteArray {
        require(payload.size + 2 <= 65535) { "JPEG segment 过长" }
        val out = ByteArray(payload.size + 4)
        out[0] = 0xFF.toByte(); out[1] = marker.toByte()
        out[2] = ((payload.size + 2) ushr 8).toByte()
        out[3] = (payload.size + 2).toByte()
        System.arraycopy(payload, 0, out, 4, payload.size)
        return out
    }

    private fun iccSegments(icc: ByteArray): List<ByteArray> {
        if (icc.isEmpty()) return emptyList()
        val maxChunk = 65519
        val count = (icc.size + maxChunk - 1) / maxChunk
        if (count > 255) return emptyList()
        val result = ArrayList<ByteArray>(count)
        for (i in 0 until count) {
            val from = i * maxChunk
            val to = min(icc.size, from + maxChunk)
            val payload = ByteArray(JpegMarkers.ICC_NAMESPACE.size + 2 + (to - from))
            System.arraycopy(JpegMarkers.ICC_NAMESPACE, 0, payload, 0, JpegMarkers.ICC_NAMESPACE.size)
            payload[JpegMarkers.ICC_NAMESPACE.size] = (i + 1).toByte()
            payload[JpegMarkers.ICC_NAMESPACE.size + 1] = count.toByte()
            System.arraycopy(icc, from, payload, JpegMarkers.ICC_NAMESPACE.size + 2, to - from)
            result += segment(0xE2, payload)
        }
        return result
    }

    /** CIPA DC-007 MPF payload, big-endian. 86 bytes, matching common Ultra HDR writers. */
    private fun buildMpfPayload(primarySize: Int, secondarySize: Int, secondaryOffset: Int): ByteArray {
        val b = ByteArray(MPF_PAYLOAD_SIZE)
        var i = 0
        fun u16(v: Int) { b[i++] = (v ushr 8).toByte(); b[i++] = v.toByte() }
        fun u32(v: Int) {
            b[i++] = (v ushr 24).toByte(); b[i++] = (v ushr 16).toByte()
            b[i++] = (v ushr 8).toByte(); b[i++] = v.toByte()
        }
        fun raw(vararg vs: Int) { for (v in vs) b[i++] = v.toByte() }
        raw(0x4D, 0x50, 0x46, 0x00) // "MPF\0"
        raw(0x4D, 0x4D, 0x00, 0x2A) // big-endian TIFF header
        u32(8) // IFD offset
        u16(3) // entries
        // MPFVersion ("0100")
        u16(0xB000); u16(7); u32(4)
        raw(0x30, 0x31, 0x30, 0x30)
        // NumberOfImages
        u16(0xB001); u16(4); u32(1); u32(2)
        // MPEntry: 2 entries x 16 bytes at offset 50 from TIFF header
        u16(0xB002); u16(7); u32(32); u32(50)
        u32(0) // next IFD
        // Primary image entry
        u32(0x00030000); u32(primarySize); u32(0); u16(0); u16(0)
        // Gain map image entry
        u32(0x00000000); u32(secondarySize); u32(secondaryOffset); u16(0); u16(0)
        check(i == MPF_PAYLOAD_SIZE) { "MPF payload 长度错误: $i" }
        return b
    }

    private fun compressJpeg(bitmap: Bitmap, quality: Int): ByteArray {
        val out = ByteArrayOutputStream()
        check(bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)) { "JPEG 编码失败" }
        return out.toByteArray()
    }
}
