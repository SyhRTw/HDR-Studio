package com.hdrstudio.app.image

import com.hdrstudio.app.model.EffectiveHdrTags
import com.hdrstudio.app.model.IptcFields
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File

class JpegContainerTest {
    private fun u16(v: Int) = byteArrayOf((v ushr 8).toByte(), v.toByte())
    private fun seg(marker: Int, payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(0xFF); out.write(marker)
        out.write(u16(payload.size + 2))
        out.write(payload)
        return out.toByteArray()
    }
    private fun app1(text: String): ByteArray =
        seg(0xE1, "http://ns.adobe.com/xap/1.0/\u0000".toByteArray(Charsets.US_ASCII) + text.toByteArray(Charsets.UTF_8))
    private fun app2Iso(payload: ByteArray): ByteArray =
        seg(0xE2, "urn:iso:std:iso:ts:21496:-1\u0000".toByteArray(Charsets.US_ASCII) + payload)

    private fun minimalJpeg(appSegments: List<ByteArray> = emptyList(), width: Int = 16, height: Int = 12): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(0xFF); out.write(0xD8)
        // JFIF APP0
        out.write(seg(0xE0, byteArrayOf('J'.code.toByte(), 'F'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 0, 1, 1, 0, 0, 1, 0, 1, 0, 0)))
        appSegments.forEach { out.write(it) }
        // SOF0
        val sof = ByteArrayOutputStream().apply {
            write(8); write(u16(height)); write(u16(width)); write(3)
            write(1); write(0x22); write(0); write(2); write(0x11); write(1); write(3); write(0x11); write(1)
        }.toByteArray()
        out.write(seg(0xC0, sof))
        // SOS + entropy + EOI
        val sos = byteArrayOf(3, 1, 0x22, 0, 2, 0x11, 1, 3, 0x11, 1, 0, 0x3F, 0)
        out.write(seg(0xDA, sos))
        out.write(byteArrayOf(0x12, 0x34, 0xFF.toByte(), 0x00, 0x56, 0x78))
        out.write(0xFF); out.write(0xD9)
        return out.toByteArray()
    }

    private fun scan(bytes: ByteArray): JpegScanResult {
        val file = File.createTempFile("jpeg-test", ".jpg")
        file.writeBytes(bytes)
        try {
            return JpegScanner.scan(file)!!
        } finally {
            file.delete()
        }
    }

    @Test
    fun scannerReadsConcatenatedImagesAndAppSegments() {
        val xmp = "<x:xmpmeta xmlns:x=\"adobe:ns:meta/\"><rdf:RDF xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\"></rdf:RDF></x:xmpmeta>"
        val bytes = minimalJpeg(listOf(app1(xmp)), 16, 12) + minimalJpeg(listOf(app1("<second/>")), 8, 4)
        val scan = scan(bytes)
        assertEquals(2, scan.images.size)
        assertEquals(16, scan.images[0].width)
        assertEquals(12, scan.images[0].height)
        assertEquals(8, scan.images[1].width)
        assertEquals(4, scan.images[1].height)
        assertEquals(xmp, JpegMetadataExtractor.primaryXmp(scan.images[0]))
        assertTrue(scan.images[1].startOffset > 0)
    }

    @Test
    fun assembledUltraHdrHasConsistentMpfGContainerAndIsoData() {
        val tags = EffectiveHdrTags(
            gainMapMin = 0f, gainMapMax = 2f, gamma = 1f,
            offsetSdr = 0.015625f, offsetHdr = 0.015625f,
            hdrCapacityMin = 0f, hdrCapacityMax = 2f,
        )
        val icc = ByteArray(700) { (it % 251).toByte() }
        val exif = "Exif\u0000\u0000".toByteArray(Charsets.US_ASCII) + ByteArray(32) { 0x11 }
        val fields = IptcFields(title = "测试", keywords = listOf("HDR"), author = "作者")
        val iptc = IptcCodec.buildPhotoshopPayload(fields)!!
        val sourceXmp = """
            <x:xmpmeta xmlns:x="adobe:ns:meta/"><rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
            <rdf:Description rdf:about="" xmlns:photoshop="http://ns.adobe.com/photoshop/1.0/"
              xmlns:hdrgm="http://ns.adobe.com/hdr-gain-map/1.0/"
              photoshop:Credit="Original Creator" hdrgm:Version="1.0"/>
            </rdf:RDF></x:xmpmeta>
        """.trimIndent()

        val base = minimalJpeg(width = 64, height = 48)
        val gain = minimalJpeg(width = 32, height = 24)
        val result = UltraHdrEncoder.assembleJpegs(
            baseJpeg = base,
            gainJpeg = gain,
            tags = tags,
            iccBytes = icc,
            exifPayload = exif,
            iptcPayload = iptc,
            sourceXmp = sourceXmp,
            preserveXmp = true,
        )
        assertTrue(result.xmpPreserved)
        val scan = scan(result.bytes)
        assertEquals(2, scan.images.size)

        val primary = scan.images[0]
        val secondary = scan.images[1]
        val primaryXmp = JpegMetadataExtractor.primaryXmp(primary)!!
        assertTrue(primaryXmp.contains("Original Creator"))
        assertFalse(primaryXmp.contains("hdrgm:GainMapMax"))
        assertTrue(primaryXmp.contains("Item:Semantic=\"GainMap\""))
        assertEquals((secondary.endOffset - secondary.startOffset).toInt(), HdrTagCodec.gainMapLength(primaryXmp))

        val secondaryXmp = JpegMetadataExtractor.primaryXmp(secondary)!!
        val parsed = HdrTagCodec.parse(secondaryXmp)
        assertEquals(2f, parsed.gainMapMax!!, 0.001f)
        assertEquals(2f, parsed.hdrCapacityMax!!, 0.001f)

        val mpfSegment = primary.segments.first { it.startsWith(JpegMarkers.MPF_NAMESPACE) }
        val mpf = MpfParser.parse(mpfSegment.payload)!!
        assertEquals(2, mpf.imageCount)
        assertEquals(2, mpf.entries.size)
        assertEquals(0L, mpf.entries[0].offset)
        assertEquals(primary.endOffset - primary.startOffset, mpf.entries[0].size)
        assertEquals(secondary.endOffset - secondary.startOffset, mpf.entries[1].size)
        // MPF offsets are relative to the TIFF header ("MM") inside the MPF segment.
        val mpfStart = result.bytes.indexOfSubsequence("MPF\u0000".toByteArray(Charsets.US_ASCII))
        assertTrue(mpfStart > 0)
        assertEquals(secondary.startOffset, (mpfStart + 4 + mpf.entries[1].offset))
        assertTrue(mpf.entries[1].offset > 0)

        val iso = JpegMetadataExtractor.isoSecondaryPayload(secondary)
        assertNotNull(iso)
        val isoTags = IsoGainMapCodec.parseSecondary(iso!!)!!
        assertEquals(2f, isoTags.gainMapMax!!, 0.001f)

        assertTrue(JpegMetadataExtractor.hasExif(primary))
        val extractedIcc = JpegMetadataExtractor.iccBytes(primary)
        assertNotNull(extractedIcc)
        assertTrue(extractedIcc!!.contentEquals(icc))
        val extractedIptc = JpegMetadataExtractor.appSegments(primary, 0xED)
            .first { it.startsWith(JpegMarkers.PHOTOSHOP_NAMESPACE) }
        assertEquals(fields, IptcCodec.parsePhotoshopPayload(extractedIptc.payload))
    }

    @Test
    fun oversizedXmpFallsBackWithoutLosingUltraHdrFields() {
        val tags = EffectiveHdrTags(0f, 2f, 1f, 0.015625f, 0.015625f, 0f, 2f)
        val huge = "<x:xmpmeta xmlns:x=\"adobe:ns:meta/\"><rdf:RDF xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\">" +
            "<rdf:Description rdf:about=\"\"><rdf:li>" + "x".repeat(80_000) + "</rdf:li></rdf:Description></rdf:RDF></x:xmpmeta>"
        val result = UltraHdrEncoder.assembleJpegs(
            baseJpeg = minimalJpeg(),
            gainJpeg = minimalJpeg(),
            tags = tags,
            iccBytes = null,
            exifPayload = null,
            iptcPayload = null,
            sourceXmp = huge,
            preserveXmp = true,
        )
        assertFalse(result.xmpPreserved)
        val scan = scan(result.bytes)
        val xmp = JpegMetadataExtractor.primaryXmp(scan.images[0])!!
        assertTrue(xmp.contains("hdrgm:Version=\"1.0\""))
        assertTrue(HdrTagCodec.parse(JpegMetadataExtractor.primaryXmp(scan.images[1])).hasGainMetadata())
    }

    private fun ByteArray.indexOfSubsequence(needle: ByteArray): Int {
        outer@ for (i in 0..(size - needle.size)) {
            for (j in needle.indices) if (this[i + j] != needle[j]) continue@outer
            return i
        }
        return -1
    }
}
