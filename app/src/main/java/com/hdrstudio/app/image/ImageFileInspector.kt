package com.hdrstudio.app.image

import android.graphics.BitmapFactory
import androidx.exifinterface.media.ExifInterface
import com.hdrstudio.app.model.ExifSummary
import com.hdrstudio.app.model.HdrTags
import com.hdrstudio.app.model.IccInfo
import com.hdrstudio.app.model.IptcFields
import com.hdrstudio.app.model.UltraHdrInspection
import java.io.File

data class FileInspection(
    val fileName: String,
    val fileSize: Long,
    val format: String,
    val mimeType: String?,
    val width: Int?,
    val height: Int?,
    val exif: ExifSummary,
    val primaryXmp: String?,
    val iptc: IptcFields?,
    val iccBytes: ByteArray?,
    val iccInfo: IccInfo?,
    val ultraHdr: UltraHdrInspection,
    val jpegScan: JpegScanResult? = null,
)

object FileFormatDetector {
    fun detect(file: File): Pair<String, String?> {
        val head = ByteArray(16)
        val n = file.inputStream().use { it.read(head) }
        if (n >= 2 && head[0] == 0xFF.toByte() && head[1] == 0xD8.toByte()) return "JPEG" to "image/jpeg"
        if (n >= 8 && head[0] == 0x89.toByte() && head[1] == 0x50.toByte() && head[2] == 0x4E.toByte() && head[3] == 0x47.toByte()) {
            return "PNG" to "image/png"
        }
        if (n >= 12 && String(head, 0, 4, Charsets.US_ASCII) == "RIFF" && String(head, 8, 4, Charsets.US_ASCII) == "WEBP") {
            return "WebP" to "image/webp"
        }
        if (n >= 12 && String(head, 4, 4, Charsets.US_ASCII) == "ftyp") {
            val brand = String(head, 8, 4, Charsets.US_ASCII).lowercase()
            return when (brand) {
                "avif", "avis" -> "AVIF" to "image/avif"
                "heic", "heix", "hevc", "hevx", "mif1", "msf1", "heim", "heis" -> "HEIF/HEIC" to "image/heic"
                else -> "HEIF/ISOBMFF" to null
            }
        }
        return "未知格式" to null
    }
}

object ImageFileInspector {
    fun inspect(file: File, displayName: String): FileInspection {
        val (format, mime) = FileFormatDetector.detect(file)
        val scan = if (format == "JPEG") runCatching { JpegScanner.scan(file) }.getOrNull() else null
        val primary = scan?.images?.firstOrNull()
        val width = primary?.width ?: readBoundsWidth(file)
        val height = primary?.height ?: readBoundsHeight(file)
        val exifSummary = readExifSummary(file)
        val primaryXmp = primary?.let { JpegMetadataExtractor.primaryXmp(it) }
        val iccBytes = primary?.let { JpegMetadataExtractor.iccBytes(it) }
        val iccInfo = iccBytes?.let { IccCodec.parse(it, "源图") }
        val iptc = primary?.let { img ->
            JpegMetadataExtractor.appSegments(img, 0xED)
                .firstOrNull { it.startsWith(JpegMarkers.PHOTOSHOP_NAMESPACE) }
                ?.let { IptcCodec.parsePhotoshopPayload(it.payload) }
        }
        val ultra = inspectJpegHdr(file, scan, primary, primaryXmp, iccBytes != null, iptc != null, format)
        return FileInspection(
            fileName = displayName,
            fileSize = file.length(),
            format = format,
            mimeType = mime,
            width = width,
            height = height,
            exif = exifSummary,
            primaryXmp = primaryXmp,
            iptc = iptc,
            iccBytes = iccBytes,
            iccInfo = iccInfo,
            ultraHdr = ultra,
            jpegScan = scan,
        )
    }

    private fun inspectJpegHdr(
        file: File,
        scan: JpegScanResult?,
        primary: JpegImage?,
        primaryXmp: String?,
        iccPresent: Boolean,
        iptcPresent: Boolean,
        format: String,
    ): UltraHdrInspection {
        if (scan == null || primary == null) {
            return UltraHdrInspection(
                format = format,
                fileSize = file.length(),
                isJpeg = format == "JPEG",
                notes = listOf("不是可解析的 JPEG，无法按 Ultra HDR 规范检查增益图。"),
            )
        }
        val primaryTags = HdrTagCodec.parse(primaryXmp)
        val primaryVersion = primaryTags.version
        val secondary = scan.images.drop(1).firstOrNull { img ->
            val xmp = JpegMetadataExtractor.primaryXmp(img)
            HdrTagCodec.hasHdrgmNamespace(xmp) || JpegMetadataExtractor.isoSecondaryPayload(img) != null
        } ?: scan.images.getOrNull(1)
        val secondaryXmp = secondary?.let { JpegMetadataExtractor.primaryXmp(it) }
        val secondaryTagsRaw = HdrTagCodec.parse(secondaryXmp)
        val isoPayload = secondary?.let { JpegMetadataExtractor.isoSecondaryPayload(it) }
        val isoTags = isoPayload?.let { IsoGainMapCodec.parseSecondary(it) }
        val secondaryTags = if (secondaryTagsRaw.hasGainMetadata()) {
            HdrTagCodec.merge(secondaryTagsRaw, isoTags ?: HdrTags.Empty)
        } else {
            isoTags ?: secondaryTagsRaw
        }
        val secondaryVersion = secondaryTags.version ?: secondaryTagsRaw.version
        val mergedTags = HdrTags(
            version = primaryVersion ?: secondaryVersion,
            gainMapMin = secondaryTags.gainMapMin ?: primaryTags.gainMapMin,
            gainMapMax = secondaryTags.gainMapMax ?: primaryTags.gainMapMax,
            gamma = secondaryTags.gamma ?: primaryTags.gamma,
            offsetSdr = secondaryTags.offsetSdr ?: primaryTags.offsetSdr,
            offsetHdr = secondaryTags.offsetHdr ?: primaryTags.offsetHdr,
            hdrCapacityMin = secondaryTags.hdrCapacityMin ?: primaryTags.hdrCapacityMin,
            hdrCapacityMax = secondaryTags.hdrCapacityMax ?: primaryTags.hdrCapacityMax,
            baseRenditionIsHdr = secondaryTags.baseRenditionIsHdr ?: primaryTags.baseRenditionIsHdr,
        )
        val isoPrimary = JpegMetadataExtractor.hasIsoPrimary(primary)
        val mpfPayload = JpegMetadataExtractor.mpf(primary)
        val mpf = mpfPayload?.let { MpfParser.parse(it) }
        val gainMapLength = HdrTagCodec.gainMapLength(primaryXmp)
        val hasGainMapImage = scan.images.size >= 2
        val hdrgmSignal = primaryVersion != null || secondaryTagsRaw.version != null ||
            (primaryXmp?.let { HdrTagCodec.hasHdrgmNamespace(it) } == true) ||
            (secondaryXmp?.let { HdrTagCodec.hasHdrgmNamespace(it) } == true) ||
            gainMapLength != null
        val isoSignal = isoPayload != null
        val isUltraHdr = hasGainMapImage && (hdrgmSignal || isoSignal)
        val notes = ArrayList<String>()
        if (!hasGainMapImage) notes += "只发现一张 JPEG 图像，没有附加增益图。"
        if (hasGainMapImage && !hdrgmSignal && !isoSignal) notes += "检测到多图 JPEG，但缺少 hdrgm 或 ISO 21496-1 增益图元数据。"
        if (gainMapLength != null && secondary != null) {
            val actual = (secondary.endOffset - secondary.startOffset).toInt()
            if (gainMapLength != actual) notes += "GContainer 声明的增益图长度为 $gainMapLength，实际读取到 $actual 字节。"
        }
        val tagsSource = when {
            secondaryTagsRaw.hasGainMetadata() -> "增益图 XMP"
            isoTags?.hasGainMetadata() == true -> "ISO 21496-1 APP2"
            primaryTags.hasGainMetadata() -> "主图 XMP"
            else -> null
        }
        return UltraHdrInspection(
            format = "JPEG",
            width = primary.width,
            height = primary.height,
            fileSize = file.length(),
            isJpeg = true,
            isUltraHdr = isUltraHdr,
            imageCount = scan.images.size,
            hasGainMapImage = hasGainMapImage,
            primaryHdrVersion = primaryVersion,
            secondaryHdrVersion = secondaryVersion,
            gainMapLength = gainMapLength,
            hasMpf = mpfPayload != null,
            mpfImageCount = mpf?.imageCount,
            hasPrimaryIsoMetadata = isoPrimary,
            hasSecondaryIsoMetadata = isoPayload != null,
            hasPrimaryXmp = primaryXmp != null,
            hasSecondaryXmp = secondaryXmp != null,
            tags = mergedTags.takeIf { it.hasGainMetadata() || it.version != null },
            tagsSource = tagsSource,
            exifPresent = JpegMetadataExtractor.hasExif(primary),
            iccPresent = iccPresent,
            iptcPresent = iptcPresent,
            notes = notes,
        )
    }

    private fun readBoundsWidth(file: File): Int? = readBounds(file)?.first
    private fun readBoundsHeight(file: File): Int? = readBounds(file)?.second
    private fun readBounds(file: File): Pair<Int, Int>? = try {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        if (opts.outWidth > 0 && opts.outHeight > 0) opts.outWidth to opts.outHeight else null
    } catch (_: Throwable) {
        null
    }

    fun readExifSummary(file: File): ExifSummary {
        return try {
            val exif = ExifInterface(file.absolutePath)
            val make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim()?.takeIf { it.isNotEmpty() }
            val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim()?.takeIf { it.isNotEmpty() }
            val date = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
            val latLong = runCatching { exif.latLong }.getOrNull()
            val hasGps = exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE) != null ||
                exif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE) != null
            val lens = exif.getAttribute(ExifInterface.TAG_LENS_MODEL)?.trim()?.takeIf { it.isNotEmpty() }
            val exposure = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)
            val iso = exif.getAttribute(ExifInterface.TAG_ISO_SPEED)
                ?: exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
            val hasAny = listOf(
                ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_DATETIME_ORIGINAL,
                ExifInterface.TAG_EXPOSURE_TIME, ExifInterface.TAG_F_NUMBER, ExifInterface.TAG_FOCAL_LENGTH,
            ).any { exif.getAttribute(it) != null }
            ExifSummary(
                make = make,
                model = model,
                dateTime = date,
                hasGps = hasGps,
                latitude = latLong?.getOrNull(0),
                longitude = latLong?.getOrNull(1),
                lens = lens,
                exposure = exposure,
                iso = iso,
                hasExif = hasAny,
            )
        } catch (_: Throwable) {
            ExifSummary()
        }
    }
}
