package com.hdrstudio.app.model

import kotlin.math.log2
import kotlin.math.pow

enum class MainTab { EDIT, SETTINGS, ABOUT }

enum class SubScreen {
    NONE, COMPARE, ICC, HDR_TAGS, IPTC, HDR_TYPES, DEVICE_INFO, HDR_CHECK, ULTRA_HDR_DETECT, ABOUT_PAGE
}

enum class IccMode { SRGB, DISPLAY_P3, REC2020, CUSTOM }

/** Parameters that drive the SDR -> HDR conversion. */
data class HdrParams(
    /** JPEG + gain map compression quality, 50..100. */
    val quality: Int = 92,
    /** Shapes how boldly the gain map is pushed into bright regions. */
    val gamma: Float = 1.0f,
    /** Exposure adjustment in EV, applied before building the base SDR image. */
    val brightnessEv: Float = 0.0f,
    /** Peak SDR/HDR luminance ratio, 1.0..8.0. 4.0 means 400 %. */
    val sdrHdrRatio: Float = 4.0f,
    /** Contrast around mid-grey, 0.5..2.0. */
    val contrast: Float = 1.0f,
)

/** Which metadata groups survive the conversion. */
data class MetadataOptions(
    val preserveMetadata: Boolean = true,
    val preserveTime: Boolean = true,
    val preserveLocation: Boolean = true,
    val preserveCamera: Boolean = true,
)

/** Editable IPTC IIM fields. Multi-valued keywords are kept as a list. */
data class IptcFields(
    val title: String = "",
    val keywords: List<String> = emptyList(),
    val headline: String = "",
    val description: String = "",
    val author: String = "",
    val copyright: String = "",
    val city: String = "",
    val state: String = "",
    val country: String = "",
    val credit: String = "",
    val dateCreated: String = "",
) {
    fun isBlank(): Boolean =
        title.isBlank() && keywords.isEmpty() && headline.isBlank() && description.isBlank() &&
            author.isBlank() && copyright.isBlank() && city.isBlank() && state.isBlank() &&
            country.isBlank() && credit.isBlank() && dateCreated.isBlank()

    fun filledFieldCount(): Int = listOf(
        title, headline, description, author, copyright, city, state, country, credit, dateCreated
    ).count { it.isNotBlank() } + if (keywords.isNotEmpty()) 1 else 0

    fun keywordText(): String = keywords.joinToString(", ")
}

/**
 * hdrgm / Ultra HDR gain map tags exactly as they appear in XMP.
 * GainMapMin / GainMapMax / HDRCapacityMin / HDRCapacityMax are log2 values.
 */
data class HdrTags(
    val version: String? = null,
    val gainMapMin: Float? = null,
    val gainMapMax: Float? = null,
    val gamma: Float? = null,
    val offsetSdr: Float? = null,
    val offsetHdr: Float? = null,
    val hdrCapacityMin: Float? = null,
    val hdrCapacityMax: Float? = null,
    val baseRenditionIsHdr: Boolean? = null,
) {
    fun hasGainMetadata(): Boolean =
        gainMapMax != null || gainMapMin != null || hdrCapacityMax != null

    /** Returns null when the tags cannot describe an SDR-base gain map. */
    fun toEffective(): EffectiveHdrTags? {
        if (baseRenditionIsHdr == true) return null
        val min = gainMapMin ?: 0f
        val max = gainMapMax ?: return null
        val g = gamma ?: 1f
        val capMin = hdrCapacityMin ?: 0f
        val capMax = hdrCapacityMax ?: max
        val offSdr = offsetSdr ?: (1f / 64f)
        val offHdr = offsetHdr ?: (1f / 64f)
        if (!min.isFinite() || !max.isFinite() || !g.isFinite()) return null
        if (!capMin.isFinite() || !capMax.isFinite()) return null
        if (!offSdr.isFinite() || !offHdr.isFinite()) return null
        if (max <= min) return null
        if (g <= 0f) return null
        if (capMax <= capMin || capMin < 0f) return null
        if (capMax > 10f || max > 10f || min < -10f) return null
        if (offSdr < 0f || offHdr < 0f) return null
        return EffectiveHdrTags(
            gainMapMin = min,
            gainMapMax = max,
            gamma = g,
            offsetSdr = offSdr,
            offsetHdr = offHdr,
            hdrCapacityMin = capMin,
            hdrCapacityMax = capMax,
        )
    }

    companion object {
        val Empty = HdrTags()
    }
}

/** Fully resolved gain map metadata used by the renderer and encoder. */
data class EffectiveHdrTags(
    val gainMapMin: Float,
    val gainMapMax: Float,
    val gamma: Float,
    val offsetSdr: Float,
    val offsetHdr: Float,
    val hdrCapacityMin: Float,
    val hdrCapacityMax: Float,
) {
    /** Largest pixel gain the gain map can encode. */
    val maxContentRatio: Float get() = 2f.pow(gainMapMax)
    /** Display headroom at which the map is applied completely. */
    val maxDisplayRatio: Float get() = 2f.pow(hdrCapacityMax)
    val minDisplayRatio: Float get() = 2f.pow(hdrCapacityMin)

    fun toHdrTags(version: String = "1.0"): HdrTags = HdrTags(
        version = version,
        gainMapMin = gainMapMin,
        gainMapMax = gainMapMax,
        gamma = gamma,
        offsetSdr = offsetSdr,
        offsetHdr = offsetHdr,
        hdrCapacityMin = hdrCapacityMin,
        hdrCapacityMax = hdrCapacityMax,
        baseRenditionIsHdr = false,
    )
}

data class ConvertedTags(
    val tags: EffectiveHdrTags,
    val shapeGamma: Float,
    val source: HdrTagSource,
)

enum class HdrTagSource { GENERATED, IMPORTED }

const val DEFAULT_GAIN_OFFSET = 0.015625f
const val APP_NAME = "HDR Studio"
const val APP_VERSION = "1.2.0"

fun HdrParams.toEffectiveTags(): EffectiveHdrTags {
    val ratio = sdrHdrRatio.coerceIn(1f, 8f)
    val log = log2(ratio)
    return EffectiveHdrTags(
        gainMapMin = 0f,
        gainMapMax = log,
        gamma = gamma.coerceIn(0.5f, 2f),
        offsetSdr = DEFAULT_GAIN_OFFSET,
        offsetHdr = DEFAULT_GAIN_OFFSET,
        hdrCapacityMin = 0f,
        hdrCapacityMax = log,
    )
}

/** Result of a local Ultra HDR inspection. */
data class UltraHdrInspection(
    val format: String,
    val width: Int? = null,
    val height: Int? = null,
    val fileSize: Long = 0L,
    val isJpeg: Boolean = false,
    val isUltraHdr: Boolean = false,
    val imageCount: Int = 0,
    val hasGainMapImage: Boolean = false,
    val primaryHdrVersion: String? = null,
    val secondaryHdrVersion: String? = null,
    val gainMapLength: Int? = null,
    val hasMpf: Boolean = false,
    val mpfImageCount: Int? = null,
    val hasPrimaryIsoMetadata: Boolean = false,
    val hasSecondaryIsoMetadata: Boolean = false,
    val hasPrimaryXmp: Boolean = false,
    val hasSecondaryXmp: Boolean = false,
    val tags: HdrTags? = null,
    val tagsSource: String? = null,
    val systemGainMapDetected: Boolean? = null,
    val exifPresent: Boolean = false,
    val iccPresent: Boolean = false,
    val iptcPresent: Boolean = false,
    val notes: List<String> = emptyList(),
)

/** Summary shown on the editing screen. */
data class SourceSummary(
    val fileName: String,
    val width: Int,
    val height: Int,
    val format: String,
    val sourceIsUltraHdr: Boolean,
    val hasGps: Boolean,
    val captureTime: String?,
    val camera: String?,
    val hasXmp: Boolean,
    val hasIptc: Boolean,
    val hasIcc: Boolean,
    val exportWidth: Int,
    val exportHeight: Int,
    val wasDownscaled: Boolean,
)

data class IccInfo(
    val description: String,
    val colorSpace: String,
    val sizeBytes: Int,
    val origin: String,
)

data class ExifSummary(
    val make: String? = null,
    val model: String? = null,
    val dateTime: String? = null,
    val hasGps: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val lens: String? = null,
    val exposure: String? = null,
    val iso: String? = null,
    val hasExif: Boolean = false,
)

data class DeviceSummary(
    val model: String,
    val manufacturer: String,
    val device: String,
    val androidVersion: String,
    val sdk: Int,
    val securityPatch: String?,
    val buildId: String?,
    val soc: String?,
    val abis: String,
)

/** Output profile chosen in the ICC screen. */
data class IccConfig(
    val mode: IccMode = IccMode.SRGB,
    val customName: String? = null,
    val customDescription: String? = null,
    val customPath: String? = null,
) {
    fun summary(): String = when (mode) {
        IccMode.SRGB -> "sRGB"
        IccMode.DISPLAY_P3 -> "Display P3"
        IccMode.REC2020 -> "Rec.2020"
        IccMode.CUSTOM -> customName?.takeIf { it.isNotBlank() } ?: "自定义 ICC"
    }
}

enum class HdrSchedulingState { UNSUPPORTED, NOT_REQUESTED, ACTIVE, NOT_EFFECTIVE, UNKNOWN }

data class HdrSchedulingResult(
    val state: HdrSchedulingState,
    val title: String,
    val detail: String,
)

data class HdrDisplaySnapshot(
    val supportedTypes: List<Int> = emptyList(),
    val currentModeHdrTypes: List<Int> = emptyList(),
    val supportedColorModes: List<Int> = emptyList(),
    val maxLuminance: Float = 0f,
    val maxAverageLuminance: Float = 0f,
    val minLuminance: Float = 0f,
    val isHdrCapable: Boolean = false,
    val hdrSdrRatio: Float? = null,
    val hdrSdrRatioAvailable: Boolean = false,
    val wideColorGamut: Boolean = false,
    val preferredColorSpaceName: String? = null,
    val screenWidth: Int = 0,
    val screenHeight: Int = 0,
    val refreshRate: Float = 0f,
    val currentModeWidth: Int = 0,
    val currentModeHeight: Int = 0,
    val windowColorMode: Int = 0,
)

data class HdrProbeSnapshot(
    val display: HdrDisplaySnapshot,
    val windowColorMode: Int,
    val windowColorModeName: String,
    val result: HdrSchedulingResult,
)

data class DeviceProfile(
    val summary: DeviceSummary,
    val display: HdrDisplaySnapshot,
    val supportedHdrTypeLabels: List<String>,
)

data class ExportResult(
    val fileName: String,
    val displayPath: String,
    val width: Int,
    val height: Int,
    val bytes: Int,
    val maxRatio: Float,
    val verifiedUltraHdr: Boolean,
    val savedUri: String?,
    val iccSummary: String,
    val metadataSummary: String,
)

fun hdrTypeLabel(type: Int): String = when (type) {
    1 -> "Dolby Vision"
    2 -> "HDR10"
    3 -> "HLG"
    4 -> "HDR10+"
    5 -> "HLG+"
    else -> "HDR 类型 $type"
}
