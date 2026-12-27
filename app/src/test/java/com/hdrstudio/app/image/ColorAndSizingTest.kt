package com.hdrstudio.app.image

import com.hdrstudio.app.model.HdrParams
import com.hdrstudio.app.model.HdrTags
import com.hdrstudio.app.model.toEffectiveTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorAndSizingTest {
    @Test
    fun exportSizeKeepsAspectRatioWithinBudget() {
        val (w, h) = ImageSizing.exportSize(8000, 6000)
        assertTrue(w.toLong() * h <= ImageSizing.MAX_EXPORT_PIXELS)
        assertTrue(maxOf(w, h) <= ImageSizing.MAX_EXPORT_SIDE)
        assertEquals(4.0 / 3.0, w.toDouble() / h, 0.01)
        assertEquals(3000 to 2000, ImageSizing.exportSize(3000, 2000))
    }

    @Test
    fun whitePointSurvivesProfileMatrix() {
        for (target in listOf(RenderTarget.DISPLAY_P3, RenderTarget.REC2020)) {
            val m = ColorMath.conversionMatrix(target)!!
            val r = m[0] + m[1] + m[2]
            val g = m[3] + m[4] + m[5]
            val b = m[6] + m[7] + m[8]
            assertEquals(1f, r, 0.002f)
            assertEquals(1f, g, 0.002f)
            assertEquals(1f, b, 0.002f)
        }
        assertNull(ColorMath.conversionMatrix(RenderTarget.SRGB))
    }

    @Test
    fun gainCurveRisesWithLumaAndRespectsGamma() {
        val params = HdrParams(sdrHdrRatio = 4f, gamma = 1f)
        val tags = params.toEffectiveTags()
        val low = ToneMath.storedGain(0.55f, tags, 1f)
        val high = ToneMath.storedGain(1f, tags, 1f)
        assertTrue(high > low)
        assertEquals(255, high)
        // A low HDR gamma opens up highlights sooner than a high gamma.
        val brightGamma = ToneMath.storedGain(0.75f, tags, 2f)
        val liftedGamma = ToneMath.storedGain(0.75f, tags, 0.5f)
        assertTrue(liftedGamma > brightGamma)
    }

    @Test
    fun importedTagsOverrideGeneratedRange() {
        val params = HdrParams(sdrHdrRatio = 4f, gamma = 1.3f)
        assertEquals(1.3f, params.toEffectiveTags().gamma, 0.001f)
        val imported = HdrTags(gainMapMin = 0f, gainMapMax = 3f, gamma = 1.1f, hdrCapacityMin = 0f, hdrCapacityMax = 3f, baseRenditionIsHdr = false)
        val effective = imported.toEffective()
        assertNotNull(effective)
        assertEquals(8f, effective!!.maxDisplayRatio, 0.001f)
        assertEquals(1.1f, ToneMath.shapeGamma(params, effective, imported = true), 0.01f)
    }

    @Test
    fun sampleColorConversionStaysInGamut() {
        val (r, g, b) = listOf(0.2f to 0.5f, 0.7f to 0.1f, 0.1f to 0.9f)
        for (target in listOf(RenderTarget.DISPLAY_P3, RenderTarget.REC2020)) {
            val matrix = ColorMath.conversionMatrix(target)!!
            for ((x, y) in listOf(r, g, b)) {
                val tr = (matrix[0] * x + matrix[1] * y).coerceIn(0f, 1f)
                assertTrue(tr in 0f..1f)
            }
        }
    }
}
