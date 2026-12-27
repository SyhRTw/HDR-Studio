package com.hdrstudio.app.image

import com.hdrstudio.app.model.EffectiveHdrTags
import kotlin.math.ceil
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.sqrt

enum class HistogramUnit { PERCENT, EV }

/**
 * A 256-bin scope snapshot. Counts are kept raw so the UI can switch between
 * linear and logarithmic height scaling without recomputing the image pass.
 */
data class HistogramData(
    val isHdr: Boolean,
    val colorSpaceLabel: String,
    val colorSpaceNote: String?,
    val red: IntArray,
    val green: IntArray,
    val blue: IntArray,
    val luma: IntArray,
    val axisMin: Float,
    val axisMax: Float,
    val unit: HistogramUnit,
    val shadowClipPercent: Float,
    val highlightClipPercent: Float?,
    val aboveSdrWhitePercent: Float?,
    val peakValue: Float,
    val medianValue: Float,
    val p99Value: Float,
    val sampleCount: Int,
)

object HistogramMath {
    const val BINS = 256

    /**
     * HDR luminance axis in stops relative to SDR white. It always leaves room
     * for at least +4 EV and rounds upward to an even EV so two-stop ticks land
     * on clean grid lines.
     */
    fun hdrAxisBounds(tags: EffectiveHdrTags): Pair<Float, Float> {
        val maxChannel = ((1f + tags.offsetSdr) * 2f.pow(tags.gainMapMax) - tags.offsetHdr)
            .coerceAtLeast(1f)
        val need = maxOf(
            4f,
            log2(maxChannel) + 0.05f,
            tags.hdrCapacityMax + 0.05f,
        )
        val max = (ceil(need / 2f) * 2f).coerceIn(4f, 16f)
        return -8f to max
    }

    fun ticks(data: HistogramData): List<Float> {
        if (!data.isHdr) return listOf(0f, 25f, 50f, 75f, 100f)
        val result = ArrayList<Float>()
        var v = data.axisMin
        while (v <= data.axisMax + 0.001f) {
            result += v
            v += 2f
        }
        return result
    }

    /** Quantile as a normalized 0..1 position in the bin array (bin centers). */
    fun quantileNormalized(counts: IntArray, total: Int, q: Float): Float {
        if (total <= 0 || counts.isEmpty()) return 0f
        val target = total * q.coerceIn(0f, 1f)
        var cumulative = 0
        for (i in counts.indices) {
            cumulative += counts[i]
            if (cumulative >= target) {
                return (i + 0.5f) / counts.size
            }
        }
        return 1f
    }

    fun highestOccupiedBin(counts: IntArray): Int {
        for (i in counts.indices.reversed()) if (counts[i] > 0) return i
        return 0
    }
}

object HistogramComputer {
    private const val SAMPLE_BUDGET = 300_000.0

    /**
     * Builds both scopes from the already processed preview:
     *
     *  - SDR: target-profile encoded R/G/B + luminance in 0..100 %.
     *  - HDR: the same base with the gain map fully applied, R/G/B and luminance
     *    expressed in EV relative to SDR white.
     *
     * Sampling is systematic so a preview-sized image stays responsive while
     * preserving the overall tonal distribution. The colour-space transform is
     * the requested ICC output space, not necessarily the on-screen preview.
     */
    fun build(
        processed: ProcessedImage,
        target: RenderTarget,
        colorSpaceLabel: String,
        colorSpaceNote: String? = null,
    ): Pair<HistogramData, HistogramData> {
        val w = processed.width
        val h = processed.height
        val basePixels = IntArray(w * h)
        processed.base.getPixels(basePixels, 0, w, 0, 0, w, h)
        val gm = processed.gainMap
        val gw = gm.width
        val gh = gm.height
        val gainPixels = IntArray(gw * gh)
        gm.getPixels(gainPixels, 0, gw, 0, 0, gw, gh)

        val tags = processed.tags
        val gainGamma = tags.gamma.coerceAtLeast(0.05f)
        val boostLut = FloatArray(256) { i ->
            val recovery = (i / 255f).pow(1f / gainGamma)
            val logBoost = tags.gainMapMin + (tags.gainMapMax - tags.gainMapMin) * recovery
            2f.pow(logBoost)
        }
        val weights = ColorMath.lumaCoefficients(target)
        val matrix = ColorMath.conversionMatrix(target)
        val m0 = matrix?.get(0) ?: 0f
        val m1 = matrix?.get(1) ?: 0f
        val m2 = matrix?.get(2) ?: 0f
        val m3 = matrix?.get(3) ?: 0f
        val m4 = matrix?.get(4) ?: 0f
        val m5 = matrix?.get(5) ?: 0f
        val m6 = matrix?.get(6) ?: 0f
        val m7 = matrix?.get(7) ?: 0f
        val m8 = matrix?.get(8) ?: 0f
        val (hdrMin, hdrMax) = HistogramMath.hdrAxisBounds(tags)
        val hdrRange = (hdrMax - hdrMin).coerceAtLeast(0.001f)
        val invHdrRange = (HistogramMath.BINS - 1) / hdrRange

        val redSdr = IntArray(HistogramMath.BINS)
        val greenSdr = IntArray(HistogramMath.BINS)
        val blueSdr = IntArray(HistogramMath.BINS)
        val lumaSdr = IntArray(HistogramMath.BINS)
        val redHdr = IntArray(HistogramMath.BINS)
        val greenHdr = IntArray(HistogramMath.BINS)
        val blueHdr = IntArray(HistogramMath.BINS)
        val lumaHdr = IntArray(HistogramMath.BINS)

        val stride = ceil(sqrt((w.toDouble() * h) / SAMPLE_BUDGET)).toInt().coerceAtLeast(1)
        var samples = 0
        var shadowClipped = 0
        var highlightClipped = 0
        var beyondSdrWhite = 0
        var peakEv = hdrMin

        fun hdrBin(ev: Float): Int =
            ((ev - hdrMin) * invHdrRange).toInt().coerceIn(0, HistogramMath.BINS - 1)

        var y = 0
        while (y < h) {
            val gainRow = (y * gh) / h * gw
            val row = y * w
            var x = 0
            while (x < w) {
                val c = basePixels[row + x]
                val sr = ColorMath.srgbDecode[(c ushr 16) and 0xFF]
                val sg = ColorMath.srgbDecode[(c ushr 8) and 0xFF]
                val sb = ColorMath.srgbDecode[c and 0xFF]

                var tr = sr
                var tg = sg
                var tb = sb
                if (matrix != null) {
                    tr = m0 * sr + m1 * sg + m2 * sb
                    tg = m3 * sr + m4 * sg + m5 * sb
                    tb = m6 * sr + m7 * sg + m8 * sb
                }
                val cr = tr.coerceIn(0f, 1f)
                val cg = tg.coerceIn(0f, 1f)
                val cb = tb.coerceIn(0f, 1f)

                val r8 = ColorMath.targetEncode8(cr, target)
                val g8 = ColorMath.targetEncode8(cg, target)
                val b8 = ColorMath.targetEncode8(cb, target)
                redSdr[r8]++
                greenSdr[g8]++
                blueSdr[b8]++
                val lumaSdrLinear = (weights[0] * cr + weights[1] * cg + weights[2] * cb).coerceIn(0f, 1f)
                lumaSdr[ColorMath.targetEncode8(lumaSdrLinear, target)]++

                if (r8 == 0 || g8 == 0 || b8 == 0) shadowClipped++
                if (r8 == 255 || g8 == 255 || b8 == 255) highlightClipped++

                val boost = boostLut[(gainPixels[gainRow + (x * gw) / w] and 0xFF)]
                val hr = ((cr + tags.offsetSdr) * boost - tags.offsetHdr).coerceAtLeast(0f)
                val hg = ((cg + tags.offsetSdr) * boost - tags.offsetHdr).coerceAtLeast(0f)
                val hb = ((cb + tags.offsetSdr) * boost - tags.offsetHdr).coerceAtLeast(0f)
                val evR = log2(hr.coerceAtLeast(1e-7f))
                val evG = log2(hg.coerceAtLeast(1e-7f))
                val evB = log2(hb.coerceAtLeast(1e-7f))
                redHdr[hdrBin(evR)]++
                greenHdr[hdrBin(evG)]++
                blueHdr[hdrBin(evB)]++

                val lumaHdrLinear = (weights[0] * hr + weights[1] * hg + weights[2] * hb).coerceAtLeast(0f)
                val evY = log2(lumaHdrLinear.coerceAtLeast(1e-7f))
                lumaHdr[hdrBin(evY)]++
                if (lumaHdrLinear > 1f) beyondSdrWhite++
                if (evY > peakEv) peakEv = evY

                samples++
                x += stride
            }
            y += stride
        }

        val safeSamples = samples.coerceAtLeast(1)
        val shadowPercent = shadowClipped * 100f / safeSamples
        val highlightPercent = highlightClipped * 100f / safeSamples
        val aboveWhitePercent = beyondSdrWhite * 100f / safeSamples

        val sdrPeakPercent = ((HistogramMath.highestOccupiedBin(lumaSdr) + 1f) / HistogramMath.BINS) * 100f
        val sdrMedianPercent = HistogramMath.quantileNormalized(lumaSdr, samples, 0.5f) * 100f
        val sdrP99Percent = HistogramMath.quantileNormalized(lumaSdr, samples, 0.99f) * 100f

        val hdrMedian = hdrMin + HistogramMath.quantileNormalized(lumaHdr, samples, 0.5f) * hdrRange
        val hdrP99 = hdrMin + HistogramMath.quantileNormalized(lumaHdr, samples, 0.99f) * hdrRange
        val hdrPeak = peakEv.coerceIn(hdrMin, hdrMax)

        val sdr = HistogramData(
            isHdr = false,
            colorSpaceLabel = colorSpaceLabel,
            colorSpaceNote = colorSpaceNote,
            red = redSdr,
            green = greenSdr,
            blue = blueSdr,
            luma = lumaSdr,
            axisMin = 0f,
            axisMax = 100f,
            unit = HistogramUnit.PERCENT,
            shadowClipPercent = shadowPercent,
            highlightClipPercent = highlightPercent,
            aboveSdrWhitePercent = null,
            peakValue = sdrPeakPercent,
            medianValue = sdrMedianPercent,
            p99Value = sdrP99Percent,
            sampleCount = samples,
        )
        val hdr = HistogramData(
            isHdr = true,
            colorSpaceLabel = colorSpaceLabel,
            colorSpaceNote = colorSpaceNote,
            red = redHdr,
            green = greenHdr,
            blue = blueHdr,
            luma = lumaHdr,
            axisMin = hdrMin,
            axisMax = hdrMax,
            unit = HistogramUnit.EV,
            shadowClipPercent = shadowPercent,
            highlightClipPercent = null,
            aboveSdrWhitePercent = aboveWhitePercent,
            peakValue = hdrPeak,
            medianValue = hdrMedian,
            p99Value = hdrP99,
            sampleCount = samples,
        )
        return sdr to hdr
    }
}
