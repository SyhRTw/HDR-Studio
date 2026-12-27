package com.hdrstudio.app.image

import android.content.Context
import android.graphics.Bitmap
import androidx.exifinterface.media.ExifInterface
import com.hdrstudio.app.model.APP_VERSION
import com.hdrstudio.app.model.MetadataOptions
import java.io.File
import java.io.FileOutputStream

/**
 * Rebuilds a small, privacy-aware EXIF block. The pixels are already rotated,
 * so Orientation is always rewritten to 1. Location, time and camera fields
 * are copied only when the corresponding toggle is on.
 */
object ExifHelper {
    private val otherTags = listOf(
        ExifInterface.TAG_IMAGE_DESCRIPTION,
        ExifInterface.TAG_ARTIST,
        ExifInterface.TAG_COPYRIGHT,
        ExifInterface.TAG_USER_COMMENT,
        ExifInterface.TAG_IMAGE_UNIQUE_ID,
        ExifInterface.TAG_X_RESOLUTION,
        ExifInterface.TAG_Y_RESOLUTION,
        ExifInterface.TAG_RESOLUTION_UNIT,
    )

    private val timeTags = listOf(
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_OFFSET_TIME,
        ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
        ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
        ExifInterface.TAG_SUBSEC_TIME,
        ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
        ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
    )

    private val gpsTags = listOf(
        ExifInterface.TAG_GPS_VERSION_ID,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_TIMESTAMP,
        ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_GPS_PROCESSING_METHOD,
        ExifInterface.TAG_GPS_AREA_INFORMATION,
        ExifInterface.TAG_GPS_MAP_DATUM,
        ExifInterface.TAG_GPS_SATELLITES,
        ExifInterface.TAG_GPS_STATUS,
        ExifInterface.TAG_GPS_MEASURE_MODE,
        ExifInterface.TAG_GPS_DOP,
        ExifInterface.TAG_GPS_SPEED_REF,
        ExifInterface.TAG_GPS_SPEED,
        ExifInterface.TAG_GPS_TRACK_REF,
        ExifInterface.TAG_GPS_TRACK,
        ExifInterface.TAG_GPS_IMG_DIRECTION_REF,
        ExifInterface.TAG_GPS_IMG_DIRECTION,
        ExifInterface.TAG_GPS_DEST_LATITUDE_REF,
        ExifInterface.TAG_GPS_DEST_LATITUDE,
        ExifInterface.TAG_GPS_DEST_LONGITUDE_REF,
        ExifInterface.TAG_GPS_DEST_LONGITUDE,
        ExifInterface.TAG_GPS_DEST_BEARING_REF,
        ExifInterface.TAG_GPS_DEST_BEARING,
        ExifInterface.TAG_GPS_DEST_DISTANCE_REF,
        ExifInterface.TAG_GPS_DEST_DISTANCE,
        ExifInterface.TAG_GPS_DIFFERENTIAL,
        ExifInterface.TAG_GPS_H_POSITIONING_ERROR,
    )

    private val cameraTags = listOf(
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_SOFTWARE,
        ExifInterface.TAG_LENS_MAKE,
        ExifInterface.TAG_LENS_MODEL,
        ExifInterface.TAG_LENS_SPECIFICATION,
        ExifInterface.TAG_LENS_SERIAL_NUMBER,
        ExifInterface.TAG_BODY_SERIAL_NUMBER,
        ExifInterface.TAG_CAMERA_OWNER_NAME,
        ExifInterface.TAG_EXIF_VERSION,
        ExifInterface.TAG_EXPOSURE_TIME,
        ExifInterface.TAG_F_NUMBER,
        ExifInterface.TAG_EXPOSURE_PROGRAM,
        ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
        ExifInterface.TAG_ISO_SPEED,
        ExifInterface.TAG_SHUTTER_SPEED_VALUE,
        ExifInterface.TAG_APERTURE_VALUE,
        ExifInterface.TAG_BRIGHTNESS_VALUE,
        ExifInterface.TAG_EXPOSURE_BIAS_VALUE,
        ExifInterface.TAG_MAX_APERTURE_VALUE,
        ExifInterface.TAG_SUBJECT_DISTANCE,
        ExifInterface.TAG_METERING_MODE,
        ExifInterface.TAG_LIGHT_SOURCE,
        ExifInterface.TAG_FLASH,
        ExifInterface.TAG_FOCAL_LENGTH,
        ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
        ExifInterface.TAG_WHITE_BALANCE,
        ExifInterface.TAG_EXPOSURE_MODE,
        ExifInterface.TAG_DIGITAL_ZOOM_RATIO,
        ExifInterface.TAG_SCENE_CAPTURE_TYPE,
        ExifInterface.TAG_SUBJECT_DISTANCE_RANGE,
        ExifInterface.TAG_SENSING_METHOD,
        ExifInterface.TAG_CUSTOM_RENDERED,
        ExifInterface.TAG_GAIN_CONTROL,
        ExifInterface.TAG_CONTRAST,
        ExifInterface.TAG_SATURATION,
        ExifInterface.TAG_SHARPNESS,
        ExifInterface.TAG_SUBJECT_AREA,
        ExifInterface.TAG_SUBJECT_LOCATION,
        ExifInterface.TAG_FOCAL_PLANE_X_RESOLUTION,
        ExifInterface.TAG_FOCAL_PLANE_Y_RESOLUTION,
        ExifInterface.TAG_FOCAL_PLANE_RESOLUTION_UNIT,
        ExifInterface.TAG_FLASH_ENERGY,
    )

    fun summary(options: MetadataOptions): String {
        if (!options.preserveMetadata) return "不保留原图 EXIF/XMP"
        val parts = ArrayList<String>()
        parts += "图像描述"
        if (options.preserveCamera) parts += "拍摄参数"
        if (options.preserveTime) parts += "时间"
        if (options.preserveLocation) parts += "位置"
        return parts.joinToString(" · ")
    }

    fun buildPayload(
        context: Context,
        sourceFile: File?,
        options: MetadataOptions,
        width: Int,
        height: Int,
    ): ByteArray? {
        if (!options.preserveMetadata) return null
        val source = sourceFile?.let { runCatching { ExifInterface(it.absolutePath) }.getOrNull() }
        val tempDir = File(context.cacheDir, "work").apply { mkdirs() }
        val temp = File(tempDir, "exif_${System.nanoTime()}.jpg")
        return try {
            FileOutputStream(temp).use { out ->
                val one = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                one.compress(Bitmap.CompressFormat.JPEG, 95, out)
                one.recycle()
            }
            val target = ExifInterface(temp.absolutePath)
            target.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
            target.setAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION, width.toString())
            target.setAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION, height.toString())
            if (source != null) {
                val tags = ArrayList<String>()
                tags += otherTags
                if (options.preserveCamera) tags += cameraTags
                if (options.preserveTime) tags += timeTags
                if (options.preserveLocation) tags += gpsTags
                for (tag in tags) {
                    val value = runCatching { source.getAttribute(tag) }.getOrNull()
                    // Long free-text fields could push the APP1 segment past JPEG's 64 KiB limit.
                    if (!value.isNullOrEmpty() && value.length <= 4096) {
                        runCatching { target.setAttribute(tag, value) }
                    }
                }
                if (options.preserveCamera) {
                    val software = runCatching { source.getAttribute(ExifInterface.TAG_SOFTWARE) }.getOrNull()
                    if (software.isNullOrBlank()) {
                        runCatching { target.setAttribute(ExifInterface.TAG_SOFTWARE, "HDR Studio $APP_VERSION") }
                    }
                }
            }
            target.saveAttributes()

            val scan = JpegScanner.scan(temp) ?: return null
            val exifSegment = scan.images.firstOrNull()?.segments?.firstOrNull {
                it.marker == 0xE1 && it.startsWith(JpegMarkers.EXIF_NAMESPACE)
            }
            exifSegment?.payload
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { temp.delete() }
        }
    }
}
