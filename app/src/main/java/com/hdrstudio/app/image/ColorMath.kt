package com.hdrstudio.app.image

import com.hdrstudio.app.model.HdrParams
import com.hdrstudio.app.model.HdrTags
import com.hdrstudio.app.model.toEffectiveTags
import com.hdrstudio.app.model.EffectiveHdrTags
import kotlin.math.pow
import kotlin.math.roundToInt

enum class RenderTarget { SRGB, DISPLAY_P3, REC2020 }

object ColorMath {
    private val srgbToXyz = doubleArrayOf(
        0.4123907992659595, 0.3575843393838780, 0.1804807884018343,
        0.2126390058715104, 0.7151686787677559, 0.0721923153607337,
        0.0193308187155918, 0.1191947797946259, 0.9505321522496607,
    )
    private val p3ToXyz = doubleArrayOf(
        0.4865709486482162, 0.2656676931690931, 0.1982172852343625,
        0.2289745640697488, 0.6917385218365064, 0.0792869140937450,
        0.0000000000000000, 0.0451133818589026, 1.0439443689009757,
    )
    private val rec2020ToXyz = doubleArrayOf(
        0.6369580483012914, 0.1446169035862083, 0.1688809751641721,
        0.2627002120112671, 0.6779980715188708, 0.0593017164698619,
        0.0000000000000000, 0.0280726930490874, 1.0609850577107910,
    )
    private val srgbToP3 = multiply(inverse(p3ToXyz), srgbToXyz)
    private val srgbToRec2020 = multiply(inverse(rec2020ToXyz), srgbToXyz)
    private val srgbLuma = floatArrayOf(0.21263901f, 0.71516868f, 0.072192315f)
    private val p3Luma = floatArrayOf(0.22897456f, 0.69173852f, 0.07928691f)
    private val rec2020Luma = floatArrayOf(0.26270021f, 0.67799807f, 0.05930172f)

    /** Luminance coefficients (Y row of the RGB-to-XYZ matrix) for a target space. */
    fun lumaCoefficients(target: RenderTarget): FloatArray = when (target) {
        RenderTarget.SRGB -> srgbLuma
        RenderTarget.DISPLAY_P3 -> p3Luma
        RenderTarget.REC2020 -> rec2020Luma
    }

    val srgbDecode = FloatArray(256) { srgbToLinear(it / 255f) }
    private val srgbEncodeTable = FloatArray(TABLE_SIZE) { i ->
        srgbEncode(i.toFloat() / (TABLE_SIZE - 1))
    }
    private val rec2020EncodeTable = FloatArray(TABLE_SIZE) { i ->
        rec2020Encode(i.toFloat() / (TABLE_SIZE - 1))
    }
    private const val TABLE_SIZE = 4096

    fun decode(encoded: Int): Float = srgbDecode[encoded and 0xFF]

    fun srgbEncode8(linear: Float): Int {
        val idx = (linear * (TABLE_SIZE - 1) + 0.5f).toInt().coerceIn(0, TABLE_SIZE - 1)
        return (srgbEncodeTable[idx] * 255f + 0.5f).toInt().coerceIn(0, 255)
    }

    fun targetEncode8(linearTarget: Float, target: RenderTarget): Int {
        val idx = (linearTarget * (TABLE_SIZE - 1) + 0.5f).toInt().coerceIn(0, TABLE_SIZE - 1)
        val value = if (target == RenderTarget.REC2020) rec2020EncodeTable[idx] else srgbEncodeTable[idx]
        return (value * 255f + 0.5f).toInt().coerceIn(0, 255)
    }

    /** null means the identity transform (sRGB). */
    fun conversionMatrix(target: RenderTarget): FloatArray? = when (target) {
        RenderTarget.SRGB -> null
        RenderTarget.DISPLAY_P3 -> FloatArray(9) { srgbToP3[it].toFloat() }
        RenderTarget.REC2020 -> FloatArray(9) { srgbToRec2020[it].toFloat() }
    }

    fun srgbToLinear(v: Float): Float =
        if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)

    fun srgbEncode(v: Float): Float =
        if (v <= 0.0031308f) 12.92f * v else 1.055f * v.pow(1f / 2.4f) - 0.055f

    /** ITU-R BT.2020 OETF (the transfer function used by the bundled Rec.2020 ICC profile). */
    fun rec2020Encode(v: Float): Float {
        val alpha = 1.09929682680944f
        val beta = 0.018053968510807f
        return if (v < beta) 4.5f * v else alpha * v.pow(0.45f) - (alpha - 1f)
    }

    private fun multiply(a: DoubleArray, b: DoubleArray): DoubleArray {
        val out = DoubleArray(9)
        for (row in 0 until 3) for (col in 0 until 3) {
            var s = 0.0
            for (k in 0 until 3) s += a[row * 3 + k] * b[k * 3 + col]
            out[row * 3 + col] = s
        }
        return out
    }

    private fun inverse(m: DoubleArray): DoubleArray {
        val a = m[0]; val b = m[1]; val c = m[2]
        val d = m[3]; val e = m[4]; val f = m[5]
        val g = m[6]; val h = m[7]; val i = m[8]
        val A = e * i - f * h
        val B = -(d * i - f * g)
        val C = d * h - e * g
        val det = a * A + b * B + c * C
        val invDet = 1.0 / det
        return doubleArrayOf(
            A * invDet, -(b * i - c * h) * invDet, (b * f - c * e) * invDet,
            B * invDet, (a * i - c * g) * invDet, -(a * f - c * d) * invDet,
            C * invDet, -(a * h - b * g) * invDet, (a * e - b * d) * invDet,
        )
    }
}

object ToneMath {
    /**
     * Encoded gain-map byte for a given perceptual luma.
     * The normalized gain recovery is `mask ^ shapeGamma`; the stored byte is
     * `shape ^ mapGamma` so a decoder applying `stored ^ (1 / mapGamma)` exactly
     * recovers the recovery curve.
     */
    fun storedGain(
        lumaEncoded: Float,
        tags: EffectiveHdrTags,
        shapeGamma: Float,
    ): Int {
        val t = ((lumaEncoded - 0.55f) / 0.45f).coerceIn(0f, 1f)
        val mask = t * t * (3f - 2f * t)
        val shape = if (shapeGamma <= 0.01f) mask else mask.pow(shapeGamma)
        val stored = shape.pow(tags.gamma.coerceAtLeast(0.05f))
        return (stored.coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
    }

    fun toneLut(params: HdrParams): FloatArray {
        val ev = params.brightnessEv.coerceIn(-2f, 2f)
        val contrast = params.contrast.coerceIn(0.2f, 3f)
        val gain = 2f.pow(ev)
        return FloatArray(256) { i ->
            var v = ColorMath.srgbDecode[i] * gain
            if (v > 0f) {
                v = 0.18f * (v / 0.18f).pow(contrast)
            }
            v.coerceIn(0f, 1f)
        }
    }

    fun shapeGamma(params: HdrParams, tags: EffectiveHdrTags, imported: Boolean): Float =
        if (imported) tags.gamma else params.gamma.coerceIn(0.3f, 2.5f)

    fun defaultTags(params: HdrParams): EffectiveHdrTags = params.toEffectiveTags()

    fun effectiveTags(params: HdrParams, importedTags: HdrTags?): EffectiveHdrTags =
        importedTags?.toEffective() ?: params.toEffectiveTags()
}
