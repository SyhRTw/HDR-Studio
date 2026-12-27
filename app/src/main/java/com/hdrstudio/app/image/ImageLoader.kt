package com.hdrstudio.app.image

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.util.Locale

object ImageLoader {
    fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && !c.isNull(idx)) c.getString(idx) else null
            } else null
        }
    }.getOrNull()

    /** Copies a picker URI into app-private storage, so later work is local and stable. */
    fun copyToCache(context: Context, uri: Uri, displayName: String?): File {
        val resolver = context.contentResolver
        val name = displayName ?: queryDisplayName(resolver, uri) ?: "image"
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
            .takeIf { it.length in 2..5 && it.all { ch -> ch.isLetterOrDigit() } } ?: "img"
        val dir = File(context.cacheDir, "work").apply { mkdirs() }
        val dest = File(dir, "input_${System.currentTimeMillis()}.$ext")
        resolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { output -> input.copyTo(output, 256 * 1024) }
        } ?: error("无法读取所选图片")
        if (dest.length() == 0L) {
            dest.delete()
            error("所选图片为空")
        }
        return dest
    }

    fun decode(file: File, maxSide: Int, maxPixels: Long): Bitmap? {
        return try {
            val source = ImageDecoder.createSource(file)
            val bmp = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val (tw, th) = ImageSizing.fit(info.size.width, info.size.height, maxSide, maxPixels)
                if (tw != info.size.width || th != info.size.height) decoder.setTargetSize(tw, th)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            ensureSrgb(bmp)
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Throwable) {
            null
        }
    }

    fun decodePreview(file: File): Bitmap? =
        decode(file, ImageSizing.PREVIEW_MAX_SIDE, ImageSizing.PREVIEW_MAX_PIXELS)

    fun decodeExport(file: File): Bitmap? =
        decode(file, ImageSizing.MAX_EXPORT_SIDE, ImageSizing.MAX_EXPORT_PIXELS)

    /**
     * ImageDecoder preserves the embedded ICC colour space. The processing
     * pipeline works in sRGB, so draw through a software Canvas to let Skia
     * perform the colour conversion when a wide-gamut source is decoded.
     */
    fun ensureSrgb(bitmap: Bitmap): Bitmap {
        val srgb = ColorSpace.get(ColorSpace.Named.SRGB)
        val cs = runCatching { bitmap.colorSpace }.getOrNull()
        if (cs == null || cs == srgb) return bitmap
        return try {
            val out = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            canvas.drawBitmap(bitmap, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG))
            out
        } catch (_: Throwable) {
            bitmap
        }
    }
}
