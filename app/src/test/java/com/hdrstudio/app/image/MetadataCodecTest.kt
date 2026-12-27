package com.hdrstudio.app.image

import com.hdrstudio.app.model.EffectiveHdrTags
import com.hdrstudio.app.model.IptcFields
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MetadataCodecTest {
    private val tags = EffectiveHdrTags(
        gainMapMin = -0.25f,
        gainMapMax = 2.0f,
        gamma = 1.25f,
        offsetSdr = 0.015625f,
        offsetHdr = 0.015625f,
        hdrCapacityMin = 0f,
        hdrCapacityMax = 2.0f,
    )

    @Test
    fun secondaryXmpRoundTrips() {
        val xmp = XmpWriter.secondary(tags)
        val parsed = HdrTagCodec.parse(xmp)
        assertEquals("1.0", parsed.version)
        assertEquals(-0.25f, parsed.gainMapMin!!, 0.0001f)
        assertEquals(2.0f, parsed.gainMapMax!!, 0.0001f)
        assertEquals(1.25f, parsed.gamma!!, 0.0001f)
        assertEquals(0.015625f, parsed.offsetSdr!!, 0.0001f)
        assertEquals(0.015625f, parsed.offsetHdr!!, 0.0001f)
        assertEquals(0f, parsed.hdrCapacityMin!!, 0.0001f)
        assertEquals(2.0f, parsed.hdrCapacityMax!!, 0.0001f)
        assertEquals(false, parsed.baseRenditionIsHdr)
        assertNotNull(parsed.toEffective())
    }

    @Test
    fun parserHandlesSingleQuotesArraysAndElementSyntax() {
        val xml = """
            <rdf:Description xmlns:hdrgm="http://ns.adobe.com/hdr-gain-map/1.0/"
              hdrgm:Version='1.0' hdrgm:GainMapMin='0 0 0' hdrgm:GainMapMax="4.5"
              hdrgm:Gamma='1.0' hdrgm:HDRCapacityMax='4.5' hdrgm:BaseRenditionIsHDR='False'/>
        """.trimIndent()
        val parsed = HdrTagCodec.parse(xml)
        assertEquals("1.0", parsed.version)
        assertEquals(0f, parsed.gainMapMin!!, 0.0001f)
        assertEquals(4.5f, parsed.gainMapMax!!, 0.0001f)
        assertEquals(false, parsed.baseRenditionIsHdr)
        assertEquals(0f, parsed.hdrCapacityMin ?: 0f, 0.0001f)
    }

    @Test
    fun parserDetectsARemappedNamespacePrefix() {
        val xml = """
            <x:xmpmeta xmlns:x="adobe:ns:meta/">
              <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
                <rdf:Description xmlns:gm="http://ns.adobe.com/hdr-gain-map/1.0/"
                  gm:Version="1.0" gm:GainMapMax="2.5" gm:Gamma="1.1" gm:HDRCapacityMax="2.5"/>
              </rdf:RDF>
            </x:xmpmeta>
        """.trimIndent()
        val parsed = HdrTagCodec.parse(xml)
        assertEquals(2.5f, parsed.gainMapMax!!, 0.0001f)
        assertEquals(1.1f, parsed.gamma!!, 0.0001f)
    }

    @Test
    fun isoMetadataRoundTrips() {
        val payload = IsoGainMapCodec.secondaryPayload(tags)
        val parsed = IsoGainMapCodec.parseSecondary(payload)!!
        assertEquals(-0.25f, parsed.gainMapMin!!, 0.0001f)
        assertEquals(2.0f, parsed.gainMapMax!!, 0.0001f)
        assertEquals(1.25f, parsed.gamma!!, 0.0001f)
        assertEquals(0.015625f, parsed.offsetSdr!!, 0.0001f)
        assertEquals(0f, parsed.hdrCapacityMin!!, 0.0001f)
        assertEquals(2.0f, parsed.hdrCapacityMax!!, 0.0001f)
        assertNotNull(parsed.toEffective())
    }

    @Test
    fun iptcRoundTripsUtf8Fields() {
        val fields = IptcFields(
            title = "山海之间",
            keywords = listOf("HDR", "夜景", "测试"),
            headline = "测试标题",
            description = "一段描述，带标点。",
            author = "HDR Studio",
            copyright = "© 2026",
            city = "杭州",
            state = "浙江",
            country = "中国",
            credit = "HDR Studio 团队",
            dateCreated = "20261227",
        )
        val payload = IptcCodec.buildPhotoshopPayload(fields)
        assertNotNull(payload)
        val parsed = IptcCodec.parsePhotoshopPayload(payload!!)
        assertEquals(fields, parsed)
    }

    @Test
    fun emptyIptcFieldsAreNotWritten() {
        assertNull(IptcCodec.buildPhotoshopPayload(IptcFields()))
    }

    @Test
    fun xmpSanitizerDropsHdrFieldsButKeepsCreatorMetadata() {
        val source = """
            <x:xmpmeta xmlns:x="adobe:ns:meta/">
              <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
                <rdf:Description rdf:about=""
                  xmlns:hdrgm="http://ns.adobe.com/hdr-gain-map/1.0/"
                  xmlns:Container="http://ns.google.com/photos/1.0/container/"
                  xmlns:photoshop="http://ns.adobe.com/photoshop/1.0/"
                  hdrgm:Version="1.0" hdrgm:GainMapMax="4.0"
                  photoshop:Credit="A Creator" photoshop:Source="Camera">
                  <Container:Directory><rdf:Seq><rdf:li>old gain map</rdf:li></rdf:Seq></Container:Directory>
                </rdf:Description>
              </rdf:RDF>
            </x:xmpmeta>
        """.trimIndent()
        val safe = XmpSanitizer.preservedRdf(source)
        assertNotNull(safe)
        assertTrue(safe!!.contains("photoshop:Credit"))
        assertFalse(safe.contains("GainMapMax"))
        assertFalse(safe.contains("Container:Directory"))
        assertFalse(safe.contains("hdrgm:"))
    }

    @Test
    fun rejectedTagsAreNotEffective() {
        val base = com.hdrstudio.app.model.HdrTags(
            version = "1.0", gainMapMin = 0f, gainMapMax = 2f, gamma = 1f,
            hdrCapacityMin = 0f, hdrCapacityMax = 2f, baseRenditionIsHdr = true,
        )
        assertNull(base.toEffective())
        val inverted = base.copy(gainMapMin = 3f, baseRenditionIsHdr = false)
        assertNull(inverted.toEffective())
    }
}
