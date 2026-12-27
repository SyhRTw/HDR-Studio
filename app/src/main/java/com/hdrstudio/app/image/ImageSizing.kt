package com.hdrstudio.app.image

/** Keeps exported resolution bounded so conversion remains memory-safe on phones. */
object ImageSizing {
    const val MAX_EXPORT_PIXELS = 16_000_000L
    const val MAX_EXPORT_SIDE = 6000
    const val PREVIEW_MAX_SIDE = 1600
    const val PREVIEW_MAX_PIXELS = 3_000_000L

    fun exportSize(width: Int, height: Int): Pair<Int, Int> = fit(width, height, MAX_EXPORT_SIDE, MAX_EXPORT_PIXELS)
    fun previewSize(width: Int, height: Int): Pair<Int, Int> = fit(width, height, PREVIEW_MAX_SIDE, PREVIEW_MAX_PIXELS)

    fun fit(width: Int, height: Int, maxSide: Int, maxPixels: Long): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 1 to 1
        var scale = 1.0
        val side = maxOf(width, height)
        if (side > maxSide) scale = minOf(scale, maxSide.toDouble() / side)
        val pixels = width.toLong() * height.toLong()
        if (pixels > maxPixels) scale = minOf(scale, kotlin.math.sqrt(maxPixels.toDouble() / pixels))
        if (scale >= 0.9999) return width to height
        return maxOf(1, (width * scale).toInt()) to maxOf(1, (height * scale).toInt())
    }
}
