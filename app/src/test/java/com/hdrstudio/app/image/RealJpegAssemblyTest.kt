package com.hdrstudio.app.image

import com.hdrstudio.app.model.EffectiveHdrTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Assembles a real (decodable) pair of JPEG fixtures, not hand-made markers. */
class RealJpegAssemblyTest {
    private fun fixture(name: String): ByteArray =
        javaClass.getResourceAsStream("/fixtures/$name")?.use { it.readBytes() }
            ?: error("missing fixture $name")

    @Test
    fun realJpegPairBecomesTwoImageUltraHdrFile() {
        val base = fixture("base_sdr.jpg")
        val gain = fixture("gain_map.jpg")
        val tags = EffectiveHdrTags(
            gainMapMin = 0f, gainMapMax = 2f, gamma = 1.1f,
            offsetSdr = 0.015625f, offsetHdr = 0.015625f,
            hdrCapacityMin = 0f, hdrCapacityMax = 2f,
        )
        val sourceXmp = """
            <x:xmpmeta xmlns:x="adobe:ns:meta/"><rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
            <rdf:Description rdf:about="" xmlns:photoshop="http://ns.adobe.com/photoshop/1.0/"
              photoshop:Credit="Fixture Credit"/>
            </rdf:RDF></x:xmpmeta>
        """.trimIndent()
        val result = UltraHdrEncoder.assembleJpegs(
            baseJpeg = base,
            gainJpeg = gain,
            tags = tags,
            iccBytes = null,
            exifPayload = null,
            iptcPayload = null,
            sourceXmp = sourceXmp,
            preserveXmp = true,
        )
        assertTrue(result.xmpPreserved)
        val dir = File("build/test-fixtures").apply { mkdirs() }
        val out = File(dir, "assembled_ultra_hdr.jpg")
        out.writeBytes(result.bytes)

        val scan = JpegScanner.scan(out)
        assertNotNull(scan)
        assertEquals(2, scan!!.images.size)
        assertEquals(96, scan.images[0].width)
        assertEquals(64, scan.images[0].height)
        assertEquals(48, scan.images[1].width)
        assertEquals(32, scan.images[1].height)

        val primaryXmp = JpegMetadataExtractor.primaryXmp(scan.images[0])
        assertNotNull(primaryXmp)
        assertTrue(primaryXmp!!.contains("Fixture Credit"))
        assertEquals(
            (scan.images[1].endOffset - scan.images[1].startOffset).toInt(),
            HdrTagCodec.gainMapLength(primaryXmp),
        )
        val secondaryXmp = JpegMetadataExtractor.primaryXmp(scan.images[1])!!
        val parsed = HdrTagCodec.parse(secondaryXmp)
        assertEquals(2f, parsed.gainMapMax!!, 0.001f)
        assertEquals(1.1f, parsed.gamma!!, 0.001f)
        assertFalse(secondaryXmp.contains("Fixture Credit"))

        val mpf = MpfParser.parse(scan.images[0].segments.first { it.startsWith(JpegMarkers.MPF_NAMESPACE) }.payload)!!
        assertEquals(2, mpf.imageCount)
        assertEquals(scan.images[0].endOffset - scan.images[0].startOffset, mpf.entries[0].size)
        assertEquals(scan.images[1].endOffset - scan.images[1].startOffset, mpf.entries[1].size)

        // The primary layer is a byte-valid JPEG for ordinary readers: it begins
        // with SOI and ends its first image with EOI; we can at least check that.
        val primary = result.bytes.copyOfRange(0, scan.images[0].endOffset.toInt())
        assertEquals(0xFF.toByte(), primary[0])
        assertEquals(0xD8.toByte(), primary[1])
        assertEquals(0xFF.toByte(), primary[primary.size - 2])
        assertEquals(0xD9.toByte(), primary[primary.size - 1])
    }
}
