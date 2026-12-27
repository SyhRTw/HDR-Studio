package com.hdrstudio.app.image

import android.graphics.Bitmap
import android.os.Build
import com.hdrstudio.app.model.EffectiveHdrTags
import com.hdrstudio.app.model.HdrParams
import com.hdrstudio.app.model.toEffectiveTags
import kotlin.math.pow

data class ProcessedImage(
    val base: Bitmap,
    val gainMap: Bitmap,
    val tags: EffectiveHdrTags,
    val shapeGamma: Float,
    val target: RenderTarget,
    val width: Int,
    val height: Int,
) {
    val widthPx: Int get() = width
    val heightPx: Int get() = height
}

/**
 * CPU-only SDR -> HDR pipeline.
 *
 * 1. Apply exposure/contrast in linear light to the SDR base.
 * 2. Derive a highlight mask from the resulting perceptual luma.
 * 3. Encode the mask as an Ultra HDR gain map; decoders recover an HDR signal
 *    up to the requested SDR/HDR brightness ratio.
 *
 * The same routine builds both live previews and the exported bitmap so the
 * preview and the output cannot drift apart.
 */
object HdrProcessor {
    fun process(
        source: Bitmap,
        params: HdrParams,
        tags: EffectiveHdrTags,
        shapeGamma: Float,
        target: RenderTarget = RenderTarget.SRGB,
        gainMapScale: Int = 2,
    ): ProcessedImage {
        val w = source.width
        val h = source.height
        require(w > 0 && h > 0)
        val sourcePixels = IntArray(w * h)
        source.getPixels(sourcePixels, 0, w, 0, 0, w, h)

        val toneLut = ToneMath.toneLut(params)
        val storedGainLut = IntArray(256) { luma ->
            ToneMath.storedGain(luma / 255f, tags, shapeGamma)
        }
        val matrix = ColorMath.conversionMatrix(target)
        val scale = gainMapScale.coerceIn(1, 4)
        val gw = (w + scale - 1) / scale
        val gh = (h + scale - 1) / scale
        val lumaSums = IntArray(gw * gh)
        val lumaCounts = IntArray(gw * gh)
        val basePixels = IntArray(w * h)

        var idx = 0
        if (matrix == null) {
            for (y in 0 until h) {
                val gy = y / scale
                for (x in 0 until w) {
                    val c = sourcePixels[idx]
                    val a = c ushr 24
                    val r8: Int
                    val g8: Int
                    val b8: Int
                    if (a == 255) {
                        r8 = (c ushr 16) and 0xFF
                        g8 = (c ushr 8) and 0xFF
                        b8 = c and 0xFF
                    } else {
                        val ia = 255 - a
                        r8 = (((c ushr 16) and 0xFF) * a + 255 * ia + 127) / 255
                        g8 = (((c ushr 8) and 0xFF) * a + 255 * ia + 127) / 255
                        b8 = ((c and 0xFF) * a + 255 * ia + 127) / 255
                    }
                    val r = toneLut[r8]
                    val g = toneLut[g8]
                    val b = toneLut[b8]
                    val or = ColorMath.srgbEncode8(r)
                    val og = ColorMath.srgbEncode8(g)
                    val ob = ColorMath.srgbEncode8(b)
                    basePixels[idx] = (0xFF shl 24) or (or shl 16) or (og shl 8) or ob
                    val luma = (54 * or + 183 * og + 19 * ob + 128) ushr 8
                    val block = gy * gw + (x / scale)
                    lumaSums[block] += luma
                    lumaCounts[block] = lumaCounts[block] + 1
                    idx++
                }
            }
        } else {
            val m0 = matrix[0]; val m1 = matrix[1]; val m2 = matrix[2]
            val m3 = matrix[3]; val m4 = matrix[4]; val m5 = matrix[5]
            val m6 = matrix[6]; val m7 = matrix[7]; val m8 = matrix[8]
            for (y in 0 until h) {
                val gy = y / scale
                for (x in 0 until w) {
                    val c = sourcePixels[idx]
                    val a = c ushr 24
                    val r8: Int
                    val g8: Int
                    val b8: Int
                    if (a == 255) {
                        r8 = (c ushr 16) and 0xFF
                        g8 = (c ushr 8) and 0xFF
                        b8 = c and 0xFF
                    } else {
                        val ia = 255 - a
                        r8 = (((c ushr 16) and 0xFF) * a + 255 * ia + 127) / 255
                        g8 = (((c ushr 8) and 0xFF) * a + 255 * ia + 127) / 255
                        b8 = ((c and 0xFF) * a + 255 * ia + 127) / 255
                    }
                    val r = toneLut[r8]
                    val g = toneLut[g8]
                    val b = toneLut[b8]
                    // Perceptual luma for the gain mask is kept in sRGB so the
                    // HDR effect does not change when the output profile changes.
                    val sr = ColorMath.srgbEncode8(r)
                    val sg = ColorMath.srgbEncode8(g)
                    val sb = ColorMath.srgbEncode8(b)
                    val tr = (m0 * r + m1 * g + m2 * b).coerceIn(0f, 1f)
                    val tg = (m3 * r + m4 * g + m5 * b).coerceIn(0f, 1f)
                    val tb = (m6 * r + m7 * g + m8 * b).coerceIn(0f, 1f)
                    val or = ColorMath.targetEncode8(tr, target)
                    val og = ColorMath.targetEncode8(tg, target)
                    val ob = ColorMath.targetEncode8(tb, target)
                    basePixels[idx] = (0xFF shl 24) or (or shl 16) or (og shl 8) or ob
                    val luma = (54 * sr + 183 * sg + 19 * sb + 128) ushr 8
                    val block = gy * gw + (x / scale)
                    lumaSums[block] += luma
                    lumaCounts[block] = lumaCounts[block] + 1
                    idx++
                }
            }
        }

        val base = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        base.setPixels(basePixels, 0, w, 0, 0, w, h)

        val gainPixels = IntArray(gw * gh)
        for (i in gainPixels.indices) {
            val count = lumaCounts[i]
            val avg = if (count > 0) lumaSums[i] / count else 0
            val v = storedGainLut[avg.coerceIn(0, 255)]
            gainPixels[i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        val gainMap = Bitmap.createBitmap(gw, gh, Bitmap.Config.ARGB_8888)
        gainMap.setPixels(gainPixels, 0, gw, 0, 0, gw, gh)

        return ProcessedImage(
            base = base,
            gainMap = gainMap,
            tags = tags,
            shapeGamma = shapeGamma,
            target = target,
            width = w,
            height = h,
        )
    }

    fun tagsForParams(params: HdrParams): EffectiveHdrTags = params.toEffectiveTags()

    fun shapeGamma(params: HdrParams, tags: EffectiveHdrTags, imported: Boolean): Float =
        if (imported) tags.gamma.coerceIn(0.05f, 4f) else params.gamma.coerceIn(0.3f, 2.5f)
}

/**
 * Attaches gain map metadata for true HDR preview on Android 14+.
 * Below API 34 (or when the device refuses gain maps) the returned bitmap is
 * still a safe copy and degrades to the SDR base rendition.
 */
object HdrPreview {
    fun withGainMap(processed: ProcessedImage): Bitmap {
        val base = processed.base
        if (Build.VERSION.SDK_INT < 34) {
            return base.copy(Bitmap.Config.ARGB_8888, false)
        }
        return try {
            val copy = base.copy(Bitmap.Config.ARGB_8888, false)
            val gm = android.graphics.Gainmap(processed.gainMap)
            val tags = processed.tags
            gm.setRatioMin(2f.pow(tags.gainMapMin), 2f.pow(tags.gainMapMin), 2f.pow(tags.gainMapMin))
            gm.setRatioMax(2f.pow(tags.gainMapMax), 2f.pow(tags.gainMapMax), 2f.pow(tags.gainMapMax))
            val gamma = 1f / tags.gamma.coerceAtLeast(0.05f)
            gm.setGamma(gamma, gamma, gamma)
            gm.setEpsilonSdr(tags.offsetSdr, tags.offsetSdr, tags.offsetSdr)
            gm.setEpsilonHdr(tags.offsetHdr, tags.offsetHdr, tags.offsetHdr)
            gm.setMinDisplayRatioForHdrTransition(tags.minDisplayRatio.coerceAtLeast(1f))
            gm.setDisplayRatioForFullHdr(tags.maxDisplayRatio.coerceAtLeast(1f))
            copy.setGainmap(gm)
            copy
        } catch (_: Throwable) {
            base.copy(Bitmap.Config.ARGB_8888, false)
        }
    }
}
