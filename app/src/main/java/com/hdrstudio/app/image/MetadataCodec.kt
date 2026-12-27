package com.hdrstudio.app.image

import com.hdrstudio.app.model.EffectiveHdrTags
import com.hdrstudio.app.model.HdrTags
import com.hdrstudio.app.model.IccInfo
import com.hdrstudio.app.model.IptcFields
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import kotlin.math.abs
import kotlin.math.roundToLong

private val HDRGM_NS = "http://ns.adobe.com/hdr-gain-map/1.0/"
private val CONTAINER_NS = "http://ns.google.com/photos/1.0/container/"
private val ITEM_NS = "http://ns.google.com/photos/1.0/container/item/"
private val XMP_NS = "http://ns.adobe.com/xap/1.0/"

object HdrTagCodec {
    private val numericName = "(Version|GainMapMin|GainMapMax|Gamma|OffsetSDR|OffsetHDR|HDRCapacityMin|HDRCapacityMax|BaseRenditionIsHDR)"

    private fun namespacePrefix(xmp: String): String {
        val m = Regex("""xmlns:([A-Za-z_][A-Za-z0-9_.-]*)\s*=\s*["']${Regex.escape(HDRGM_NS)}["']""").find(xmp)
        return m?.groupValues?.get(1) ?: "hdrgm"
    }

    fun parse(raw: String?): HdrTags {
        if (raw.isNullOrBlank()) return HdrTags()
        val prefix = namespacePrefix(raw)
        val esc = Regex.escape(prefix)
        val attrRegex = Regex("""(?:$esc|hdrgm):$numericName\s*=\s*(?:"([^"]*)"|'([^']*)')""")
        val elemRegex = Regex("""<(?:$esc|hdrgm):$numericName(?:\s[^>]*)?>\s*([^<]*?)\s*</(?:$esc|hdrgm):$numericName>""")
        val values = HashMap<String, String>()
        for (m in attrRegex.findAll(raw)) {
            val name = m.groupValues[1]
            val v = m.groupValues[2].ifEmpty { m.groupValues[3] }
            values.putIfAbsent(name, v)
        }
        for (m in elemRegex.findAll(raw)) {
            val name = m.groupValues[1]
            values.putIfAbsent(name, m.groupValues[2])
        }
        fun num(name: String): Float? {
            val text = values[name]?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            return text.split(Regex("[\\s,]+")).firstOrNull()?.toFloatOrNull()
        }
        fun bool(name: String): Boolean? = when (values[name]?.trim()?.lowercase()) {
            "true", "1" -> true
            "false", "0" -> false
            else -> null
        }
        return HdrTags(
            version = values["Version"]?.trim()?.trim('"'),
            gainMapMin = num("GainMapMin"),
            gainMapMax = num("GainMapMax"),
            gamma = num("Gamma"),
            offsetSdr = num("OffsetSDR"),
            offsetHdr = num("OffsetHDR"),
            hdrCapacityMin = num("HDRCapacityMin"),
            hdrCapacityMax = num("HDRCapacityMax"),
            baseRenditionIsHdr = bool("BaseRenditionIsHDR"),
        )
    }

    fun merge(preferred: HdrTags, fallback: HdrTags): HdrTags = HdrTags(
        version = preferred.version ?: fallback.version,
        gainMapMin = preferred.gainMapMin ?: fallback.gainMapMin,
        gainMapMax = preferred.gainMapMax ?: fallback.gainMapMax,
        gamma = preferred.gamma ?: fallback.gamma,
        offsetSdr = preferred.offsetSdr ?: fallback.offsetSdr,
        offsetHdr = preferred.offsetHdr ?: fallback.offsetHdr,
        hdrCapacityMin = preferred.hdrCapacityMin ?: fallback.hdrCapacityMin,
        hdrCapacityMax = preferred.hdrCapacityMax ?: fallback.hdrCapacityMax,
        baseRenditionIsHdr = preferred.baseRenditionIsHdr ?: fallback.baseRenditionIsHdr,
    )

    fun hasHdrgmNamespace(raw: String?): Boolean =
        raw != null && raw.contains(HDRGM_NS)

    /** Length declared by the GContainer XMP for the GainMap item, when present. */
    fun gainMapLength(xmp: String?): Int? {
        if (xmp == null) return null
        val forward = Regex(
            """Semantic\s*=\s*["']GainMap["'][^>]{0,400}?Length\s*=\s*["'](\d+)["']""",
            RegexOption.DOT_MATCHES_ALL,
        ).find(xmp)
        val backward = Regex(
            """Length\s*=\s*["'](\d+)["'][^>]{0,400}?Semantic\s*=\s*["']GainMap["']""",
            RegexOption.DOT_MATCHES_ALL,
        ).find(xmp)
        return (forward ?: backward)?.groupValues?.get(1)?.toIntOrNull()
    }

    fun primaryXmpTags(primaryXmp: String?): HdrTags = parse(primaryXmp)
}

object XmpSanitizer {
    /**
     * Keeps the user's/creator's XMP but removes HDR gain-map data and stale
     * orientation/dimension fields from a converted image. Returns null when
     * there is nothing safe to keep.
     */
    fun preservedRdf(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        // Refuse to carry over foreign prefixes bound to HDR namespaces; the
        // regenerated Ultra HDR block must be the only HDR gain-map description.
        val bindings = Regex("""xmlns:([A-Za-z_][A-Za-z0-9_.-]*)\s*=\s*["']([^"']*)["']""").findAll(raw)
            .map { it.groupValues[1] to it.groupValues[2] }
            .toList()
        for ((prefix, uri) in bindings) {
            if (uri == HDRGM_NS && prefix != "hdrgm") return null
            if ((uri == CONTAINER_NS || uri == ITEM_NS) && prefix !in setOf("Container", "Item")) return null
        }
        val rdfMatch = Regex("""<rdf:RDF\b[^>]*>(.*)</rdf:RDF>""", RegexOption.DOT_MATCHES_ALL).find(raw) ?: return null
        var body = rdfMatch.groupValues[1]
        body = body.replace(Regex("""<Container:Directory\b[^>]*>.*?</Container:Directory>""", RegexOption.DOT_MATCHES_ALL), "")
        body = body.replace(Regex("""\s+xmlns:(?:hdrgm|Container|Item)\s*=\s*(?:"[^"]*"|'[^']*')"""), "")
        body = body.replace(Regex("""\s+(?:hdrgm|Container|Item):[A-Za-z0-9_.-]+\s*=\s*(?:"[^"]*"|'[^']*')"""), "")
        body = body.replace(
            Regex("""\s+(?:tiff:(?:Orientation|ImageWidth|ImageLength)|exif:PixelXDimension|exif:PixelYDimension|hdrgm:Version)\s*=\s*(?:"[^"]*"|'[^']*')"""),
            "",
        )
        if (body.contains("hdrgm:") || body.contains("Container:Directory") || body.contains("Container:Item")) return null
        return body.trim().ifEmpty { null }
    }

    fun extraNamespaces(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val result = LinkedHashMap<String, String>()
        for (tag in listOf("x:xmpmeta", "rdf:RDF", "rdf:Description")) {
            val start = Regex("""<$tag\b[^>]*>""").find(raw)?.value ?: continue
            for (m in Regex("""xmlns:([A-Za-z_][A-Za-z0-9_.-]*)\s*=\s*["']([^"']*)["']""").findAll(start)) {
                val prefix = m.groupValues[1]
                if (prefix in setOf("x", "rdf", "hdrgm", "Container", "Item")) continue
                result.putIfAbsent(prefix, m.groupValues[2])
            }
        }
        return result.entries.joinToString(" ") { "xmlns:${it.key}=\"${it.value}\"" }
    }
}

object XmpWriter {
    private fun esc(s: String): String = s
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun fmt(v: Float): String {
        val rounded = kotlin.math.round(v * 1_000_000f) / 1_000_000f
        return if (rounded == kotlin.math.round(rounded)) rounded.toInt().toString() else rounded.toString()
    }

    fun primary(
        secondaryLength: Int,
        tags: EffectiveHdrTags,
        preservedRdf: String?,
        extraNamespaces: String?,
    ): String {
        val ns = extraNamespaces?.takeIf { it.isNotBlank() }?.let { " $it" } ?: ""
        val preserved = preservedRdf?.takeIf { it.isNotBlank() }?.let { "\n$it\n" } ?: ""
        return "<x:xmpmeta xmlns:x=\"adobe:ns:meta/\" x:xmptk=\"HDR Studio 1.0\"$ns>" +
            "<rdf:RDF xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\">" +
            preserved +
            "<rdf:Description rdf:about=\"\"" +
            " xmlns:Container=\"http://ns.google.com/photos/1.0/container/\"" +
            " xmlns:Item=\"http://ns.google.com/photos/1.0/container/item/\"" +
            " xmlns:hdrgm=\"http://ns.adobe.com/hdr-gain-map/1.0/\"" +
            " hdrgm:Version=\"1.0\">" +
            "<Container:Directory><rdf:Seq>" +
            "<rdf:li rdf:parseType=\"Resource\"><Item:Item Item:Semantic=\"Primary\" Item:Mime=\"image/jpeg\"/></rdf:li>" +
            "<rdf:li rdf:parseType=\"Resource\"><Item:Item Item:Semantic=\"GainMap\" Item:Mime=\"image/jpeg\" Item:Length=\"$secondaryLength\"/></rdf:li>" +
            "</rdf:Seq></Container:Directory>" +
            "</rdf:Description>" +
            "</rdf:RDF></x:xmpmeta>"
    }

    fun secondary(tags: EffectiveHdrTags): String = buildString {
        append("<x:xmpmeta xmlns:x=\"adobe:ns:meta/\" x:xmptk=\"HDR Studio 1.0\">")
        append("<rdf:RDF xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\">")
        append("<rdf:Description rdf:about=\"\"")
        append(" xmlns:hdrgm=\"http://ns.adobe.com/hdr-gain-map/1.0/\"")
        append(" hdrgm:Version=\"1.0\"")
        append(" hdrgm:GainMapMin=\"${fmt(tags.gainMapMin)}\"")
        append(" hdrgm:GainMapMax=\"${fmt(tags.gainMapMax)}\"")
        append(" hdrgm:Gamma=\"${fmt(tags.gamma)}\"")
        append(" hdrgm:OffsetSDR=\"${fmt(tags.offsetSdr)}\"")
        append(" hdrgm:OffsetHDR=\"${fmt(tags.offsetHdr)}\"")
        append(" hdrgm:HDRCapacityMin=\"${fmt(tags.hdrCapacityMin)}\"")
        append(" hdrgm:HDRCapacityMax=\"${fmt(tags.hdrCapacityMax)}\"")
        append(" hdrgm:BaseRenditionIsHDR=\"False\"/>")
        append("</rdf:RDF></x:xmpmeta>")
    }

    fun tagsFromEffective(tags: EffectiveHdrTags): HdrTags = tags.toHdrTags()
}

object IptcCodec {
    private const val MARKER = 0x1C
    private val UTF8_G = byteArrayOf(0x1B, 0x25, 0x47)

    fun buildPhotoshopPayload(fields: IptcFields): ByteArray? {
        if (fields.isBlank()) return null
        val iim = buildIim(fields)
        if (iim.isEmpty()) return null
        if (iim.size > 64_000) return null
        val out = ByteArrayOutputStream()
        out.write(JpegMarkers.PHOTOSHOP_NAMESPACE)
        out.write("8BIM".toByteArray(Charsets.US_ASCII))
        out.write(0x04); out.write(0x04) // IPTC-NAA record
        out.write(0x00); out.write(0x00) // empty Pascal string, even padded
        writeU32(out, iim.size.toLong())
        out.write(iim)
        if (iim.size % 2 == 1) out.write(0)
        return out.toByteArray()
    }

    private fun buildIim(f: IptcFields): ByteArray {
        val out = ByteArrayOutputStream()
        dataset(out, 1, 90, UTF8_G)
        text(out, 2, 5, f.title)
        for (kw in f.keywords) text(out, 2, 25, kw)
        text(out, 2, 80, f.author)
        text(out, 2, 90, f.city)
        text(out, 2, 95, f.state)
        text(out, 2, 101, f.country)
        text(out, 2, 105, f.headline)
        text(out, 2, 110, f.credit)
        text(out, 2, 116, f.copyright)
        text(out, 2, 120, f.description)
        val digits = f.dateCreated.filter { it.isDigit() }
        if (digits.length >= 8) text(out, 2, 55, digits.substring(0, 8))
        return out.toByteArray()
    }

    private fun text(out: ByteArrayOutputStream, record: Int, dataset: Int, value: String) {
        if (value.isBlank()) return
        dataset(out, record, dataset, value.toByteArray(Charsets.UTF_8))
    }

    private fun dataset(out: ByteArrayOutputStream, record: Int, dataset: Int, value: ByteArray) {
        val v = if (value.size > 0x7FF0) value.copyOf(0x7FF0) else value
        out.write(MARKER); out.write(record); out.write(dataset)
        out.write((v.size ushr 8) and 0xFF); out.write(v.size and 0xFF)
        out.write(v)
    }

    fun parsePhotoshopPayload(payload: ByteArray): IptcFields? {
        if (payload.size < JpegMarkers.PHOTOSHOP_NAMESPACE.size) return null
        if (!payload.startsWithBytes(JpegMarkers.PHOTOSHOP_NAMESPACE)) return null
        var pos = 0
        val ns = JpegMarkers.PHOTOSHOP_NAMESPACE.size
        // Find the signature even if we were handed the payload without Photoshop header.
        if (payload.startsWithBytes("8BIM".toByteArray(Charsets.US_ASCII))) pos = 0 else pos = ns
        while (pos + 12 <= payload.size) {
            if (payload[pos] != '8'.code.toByte() || payload[pos + 1] != 'B'.code.toByte() ||
                payload[pos + 2] != 'I'.code.toByte() || payload[pos + 3] != 'M'.code.toByte()
            ) {
                pos++
                continue
            }
            var p = pos + 4
            if (p + 2 > payload.size) break
            val id = ((payload[p].toInt() and 0xFF) shl 8) or (payload[p + 1].toInt() and 0xFF)
            p += 2
            if (p >= payload.size) break
            val nameLen = payload[p].toInt() and 0xFF
            p += 1 + nameLen
            if ((1 + nameLen) % 2 == 1) p += 1
            if (p + 4 > payload.size) break
            val size = readU32(payload, p).toInt()
            p += 4
            if (size < 0 || p + size > payload.size) break
            val data = payload.copyOfRange(p, p + size)
            if (id == 0x0404) return parseIim(data)
            pos = p + size + (size % 2)
        }
        return null
    }

    fun parseIim(data: ByteArray): IptcFields? {
        var pos = 0
        var title = ""
        var headline = ""
        var description = ""
        var author = ""
        var copyright = ""
        var city = ""
        var state = ""
        var country = ""
        var credit = ""
        var date = ""
        val keywords = ArrayList<String>()
        var utf8 = false
        var found = false
        while (pos + 5 <= data.size) {
            if (data[pos].toInt() and 0xFF != MARKER) { pos++; continue }
            val record = data[pos + 1].toInt() and 0xFF
            val dataset = data[pos + 2].toInt() and 0xFF
            var len = ((data[pos + 3].toInt() and 0xFF) shl 8) or (data[pos + 4].toInt() and 0xFF)
            pos += 5
            if (len and 0x8000 != 0) {
                // Extended dataset length: next 4 bytes, low 15 bits were flags.
                if (pos + 4 > data.size) break
                len = readU32(data, pos).toInt()
                pos += 4
            }
            if (len < 0 || pos + len > data.size) break
            val bytes = data.copyOfRange(pos, pos + len)
            pos += len
            found = true
            if (record == 1 && dataset == 90) {
                utf8 = bytes.contentEquals(UTF8_G) || bytes.contentEquals(byteArrayOf(0x1B, 0x25, 0x47))
                continue
            }
            if (record != 2) continue
            val text = decode(bytes, utf8)
            when (dataset) {
                5 -> title = text
                25 -> if (text.isNotBlank()) keywords += text
                55 -> date = text.filter { it.isDigit() }.take(8)
                80 -> author = text
                90 -> city = text
                95 -> state = text
                101 -> country = text
                105 -> headline = text
                110 -> credit = text
                116 -> copyright = text
                120 -> description = text
            }
        }
        if (!found) return null
        return IptcFields(
            title = title, keywords = keywords, headline = headline, description = description,
            author = author, copyright = copyright, city = city, state = state, country = country,
            credit = credit, dateCreated = date,
        )
    }

    private fun decode(bytes: ByteArray, preferUtf8: Boolean): String {
        val trimmed = bytes.dropLastWhile { it == 0.toByte() }.toByteArray()
        fun attempt(charset: java.nio.charset.Charset): String? = try {
            val dec = charset.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            dec.decode(ByteBuffer.wrap(trimmed)).toString().trim()
        } catch (_: Exception) {
            null
        }
        if (preferUtf8) return attempt(StandardCharsets.UTF_8) ?: String(trimmed, StandardCharsets.ISO_8859_1).trim()
        return attempt(StandardCharsets.UTF_8) ?: String(trimmed, StandardCharsets.ISO_8859_1).trim()
    }

    private fun readU32(b: ByteArray, off: Int): Long =
        ((b[off].toLong() and 0xFF) shl 24) or ((b[off + 1].toLong() and 0xFF) shl 16) or
            ((b[off + 2].toLong() and 0xFF) shl 8) or (b[off + 3].toLong() and 0xFF)

    private fun writeU32(out: ByteArrayOutputStream, v: Long) {
        out.write(((v ushr 24) and 0xFF).toInt()); out.write(((v ushr 16) and 0xFF).toInt())
        out.write(((v ushr 8) and 0xFF).toInt()); out.write((v and 0xFF).toInt())
    }
}

object IsoGainMapCodec {
    /**
     * ISO 21496-1 gain map metadata appended to an APP2 segment. Values mirror
     * the XMP hdrgm tags; base/alternate HDR headroom are log2 capabilities.
     */
    fun secondaryPayload(tags: EffectiveHdrTags): ByteArray {
        val out = ByteArrayOutputStream(128)
        writeU16(out, 0) // minimum_version
        writeU16(out, 0) // writer_version
        out.write(0) // flags: one gain-map channel, base colour space
        rational(out, tags.hdrCapacityMin, signed = false)
        rational(out, tags.hdrCapacityMax, signed = false)
        rational(out, tags.gainMapMin, signed = true)
        rational(out, tags.gainMapMax, signed = true)
        rational(out, tags.gamma, signed = false)
        rational(out, tags.offsetSdr, signed = true)
        rational(out, tags.offsetHdr, signed = true)
        return out.toByteArray()
    }

    val primaryVersionPayload: ByteArray = byteArrayOf(0, 0, 0, 0)

    fun parseSecondary(payload: ByteArray): HdrTags? {
        if (payload.size < 8) return null
        var p = 0
        readU16(payload, p); p += 2
        readU16(payload, p); p += 2
        if (p >= payload.size) return null
        val flags = payload[p].toInt() and 0xFF; p++
        val channelCount = if (flags and 0x80 != 0) 3 else 1
        fun readFrac(): Pair<Long, Long>? {
            if (p + 8 > payload.size) return null
            val n = readS32(payload, p).toLong()
            val d = readU32(payload, p + 4)
            p += 8
            return n to d
        }
        val base = readFrac() ?: return null
        val alt = readFrac() ?: return null
        fun ratio(frac: Pair<Long, Long>): Float {
            if (frac.second == 0L) return 0f
            return frac.first.toFloat() / frac.second.toFloat()
        }
        var gainMin: Float? = null
        var gainMax: Float? = null
        var gamma: Float? = null
        var offSdr: Float? = null
        var offHdr: Float? = null
        for (c in 0 until channelCount) {
            val a = readFrac() ?: break
            val b = readFrac() ?: break
            val g = readFrac() ?: break
            val o1 = readFrac() ?: break
            val o2 = readFrac() ?: break
            if (c == 0) {
                gainMin = ratio(a); gainMax = ratio(b); gamma = ratio(g); offSdr = ratio(o1); offHdr = ratio(o2)
            }
        }
        return HdrTags(
            version = "1.0",
            gainMapMin = gainMin,
            gainMapMax = gainMax,
            gamma = gamma,
            offsetSdr = offSdr,
            offsetHdr = offHdr,
            hdrCapacityMin = ratio(base),
            hdrCapacityMax = ratio(alt),
            baseRenditionIsHdr = false,
        )
    }

    private fun rational(out: ByteArrayOutputStream, value: Float, signed: Boolean) {
        val scaled = (value.toDouble() * 1_000_000.0).roundToLong()
        if (scaled == 0L) {
            writeU32(out, 0); writeU32(out, 1); return
        }
        var n = abs(scaled)
        var d = 1_000_000L
        while (d > 1 && n % 2 == 0L && d % 2 == 0L) { n /= 2; d /= 2 }
        var div = 5L
        while (div <= d && d % div == 0L && n % div == 0L) { n /= div; d /= div }
        val numerator = if (scaled < 0) -n else n
        writeU32(out, numerator and 0xFFFFFFFFL)
        writeU32(out, d)
    }

    private fun writeU16(out: ByteArrayOutputStream, v: Int) {
        out.write((v ushr 8) and 0xFF); out.write(v and 0xFF)
    }

    private fun writeU32(out: ByteArrayOutputStream, v: Long) {
        out.write(((v ushr 24) and 0xFF).toInt()); out.write(((v ushr 16) and 0xFF).toInt())
        out.write(((v ushr 8) and 0xFF).toInt()); out.write((v and 0xFF).toInt())
    }

    private fun readU16(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)

    private fun readU32(b: ByteArray, off: Int): Long =
        ((b[off].toLong() and 0xFF) shl 24) or ((b[off + 1].toLong() and 0xFF) shl 16) or
            ((b[off + 2].toLong() and 0xFF) shl 8) or (b[off + 3].toLong() and 0xFF)

    private fun readS32(b: ByteArray, off: Int): Int = readU32(b, off).toInt()
}

object IccCodec {
    private fun u32(b: ByteArray, off: Int): Long =
        ((b[off].toLong() and 0xFF) shl 24) or ((b[off + 1].toLong() and 0xFF) shl 16) or
            ((b[off + 2].toLong() and 0xFF) shl 8) or (b[off + 3].toLong() and 0xFF)

    fun supportsRgb(bytes: ByteArray): Boolean {
        if (bytes.size < 132) return false
        if (String(bytes, 36, 4, Charsets.US_ASCII) != "acsp") return false
        return String(bytes, 16, 4, Charsets.US_ASCII).trim() == "RGB"
    }

    fun parse(bytes: ByteArray, origin: String): IccInfo? {
        if (bytes.size < 132) return null
        val colorSpace = String(bytes, 16, 4, Charsets.US_ASCII).trim().ifEmpty { "Unknown" }
        val count = (u32(bytes, 128).toInt()).coerceAtMost(256)
        var description: String? = null
        for (i in 0 until count) {
            val e = 132 + i * 12
            if (e + 12 > bytes.size) break
            val sig = String(bytes, e, 4, Charsets.US_ASCII)
            if (sig != "desc") continue
            val off = u32(bytes, e + 4).toInt()
            val size = u32(bytes, e + 8).toInt()
            if (off < 0 || size < 12 || off + size > bytes.size) break
            val type = String(bytes, off, 4, Charsets.US_ASCII)
            description = when (type) {
                "desc" -> {
                    val n = u32(bytes, off + 8).toInt().coerceIn(0, size - 12)
                    String(bytes, off + 12, n, Charsets.US_ASCII).trimEnd('\u0000').trim()
                }
                "mluc" -> {
                    val records = u32(bytes, off + 8).toInt()
                    val recordSize = u32(bytes, off + 12).toInt()
                    if (records > 0 && recordSize >= 12 && off + 28 <= bytes.size) {
                        val len = u32(bytes, off + 20).toInt()
                        val strOff = off + u32(bytes, off + 24).toInt()
                        if (len > 0 && strOff >= 0 && strOff + len <= bytes.size) {
                            String(bytes, strOff, len, Charsets.UTF_16BE).trimEnd('\u0000').trim()
                        } else null
                    } else null
                }
                else -> null
            }
            break
        }
        return IccInfo(
            description = description?.takeIf { it.isNotBlank() } ?: "$colorSpace 配置文件",
            colorSpace = colorSpace,
            sizeBytes = bytes.size,
            origin = origin,
        )
    }
}

/** Small helper used when parsing malformed-yet-common XMP text. */
fun String.hdrgmFallbackTags(): HdrTags = HdrTagCodec.parse(this)
