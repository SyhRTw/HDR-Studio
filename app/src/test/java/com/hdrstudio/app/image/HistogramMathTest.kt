package com.hdrstudio.app.image

import com.hdrstudio.app.model.EffectiveHdrTags
import com.hdrstudio.app.model.HdrParams
import com.hdrstudio.app.model.toEffectiveTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HistogramMathTest {
    private val baseTags = HdrParams(sdrHdrRatio = 4f).toEffectiveTags()

    @Test
    fun hdrAxisAlwaysCoversFullGainAndRoundsToEvenStops() {
        val (min4, max4) = HistogramMath.hdrAxisBounds(baseTags)
        assertEquals(-8f, min4, 0f)
        assertEquals(4f, max4, 0f)

        val larger = EffectiveHdrTags(
            gainMapMin = 0f, gainMapMax = 4.7f, gamma = 1f,
            offsetSdr = 0.015625f, offsetHdr = 0.015625f,
            hdrCapacityMin = 0f, hdrCapacityMax = 4.7f,
        )
        val (_, maxLarger) = HistogramMath.hdrAxisBounds(larger)
        assertEquals(6f, maxLarger, 0f)
        assertTrue(maxLarger >= larger.gainMapMax)
    }

    @Test
    fun ticksCoverTheWholeSdrAndHdrAxes() {
        val sdr = HistogramData(
            isHdr = false, colorSpaceLabel = "sRGB", colorSpaceNote = null,
            red = IntArray(256), green = IntArray(256), blue = IntArray(256), luma = IntArray(256),
            axisMin = 0f, axisMax = 100f, unit = HistogramUnit.PERCENT,
            shadowClipPercent = 0f, highlightClipPercent = 0f, aboveSdrWhitePercent = null,
            peakValue = 100f, medianValue = 50f, p99Value = 99f, sampleCount = 1,
        )
        assertEquals(listOf(0f, 25f, 50f, 75f, 100f), HistogramMath.ticks(sdr))

        val hdr = sdr.copy(
            isHdr = true, axisMin = -8f, axisMax = 6f, unit = HistogramUnit.EV,
            highlightClipPercent = null, aboveSdrWhitePercent = 0f,
        )
        assertEquals(listOf(-8f, -6f, -4f, -2f, 0f, 2f, 4f, 6f), HistogramMath.ticks(hdr))
    }

    @Test
    fun quantilesUseBinCentersAndHandleZeroTotal() {
        val counts = intArrayOf(0, 1, 1, 0)
        assertEquals(0.375f, HistogramMath.quantileNormalized(counts, total = 2, q = 0.5f), 0.0001f)
        assertEquals(0.625f, HistogramMath.quantileNormalized(counts, total = 2, q = 0.99f), 0.0001f)
        assertEquals(0f, HistogramMath.quantileNormalized(counts, total = 0, q = 0.5f), 0f)
        assertEquals(2, HistogramMath.highestOccupiedBin(counts))
    }
}
