package com.hdrstudio.app.data

import android.content.Context
import com.hdrstudio.app.model.HdrParams
import com.hdrstudio.app.model.HdrTags
import com.hdrstudio.app.model.IccConfig
import com.hdrstudio.app.model.IccMode
import com.hdrstudio.app.model.MetadataOptions
import org.json.JSONObject

class SettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("hdr_studio_settings", Context.MODE_PRIVATE)

    var prefix: String
        get() = prefs.getString(KEY_PREFIX, "HDR") ?: "HDR"
        set(value) { prefs.edit().putString(KEY_PREFIX, value).apply() }

    fun params(): HdrParams = HdrParams(
        quality = prefs.getInt(KEY_QUALITY, 92).coerceIn(50, 100),
        gamma = prefs.getFloat(KEY_GAMMA, 1.0f).coerceIn(0.5f, 2.0f),
        brightnessEv = prefs.getFloat(KEY_BRIGHTNESS, 0.0f).coerceIn(-2f, 2f),
        sdrHdrRatio = prefs.getFloat(KEY_RATIO, 4.0f).coerceIn(1f, 8f),
        contrast = prefs.getFloat(KEY_CONTRAST, 1.0f).coerceIn(0.5f, 2f),
    )

    fun saveParams(p: HdrParams) {
        prefs.edit()
            .putInt(KEY_QUALITY, p.quality)
            .putFloat(KEY_GAMMA, p.gamma)
            .putFloat(KEY_BRIGHTNESS, p.brightnessEv)
            .putFloat(KEY_RATIO, p.sdrHdrRatio)
            .putFloat(KEY_CONTRAST, p.contrast)
            .apply()
    }

    fun metadataOptions(): MetadataOptions = MetadataOptions(
        preserveMetadata = prefs.getBoolean(KEY_PRESERVE, true),
        preserveTime = prefs.getBoolean(KEY_PRESERVE_TIME, true),
        preserveLocation = prefs.getBoolean(KEY_PRESERVE_LOCATION, true),
        preserveCamera = prefs.getBoolean(KEY_PRESERVE_CAMERA, true),
    )

    fun saveMetadataOptions(o: MetadataOptions) {
        prefs.edit()
            .putBoolean(KEY_PRESERVE, o.preserveMetadata)
            .putBoolean(KEY_PRESERVE_TIME, o.preserveTime)
            .putBoolean(KEY_PRESERVE_LOCATION, o.preserveLocation)
            .putBoolean(KEY_PRESERVE_CAMERA, o.preserveCamera)
            .apply()
    }

    fun iccConfig(): IccConfig {
        val mode = runCatching { IccMode.valueOf(prefs.getString(KEY_ICC_MODE, IccMode.SRGB.name)!!) }
            .getOrDefault(IccMode.SRGB)
        return IccConfig(
            mode = mode,
            customName = prefs.getString(KEY_ICC_NAME, null),
            customDescription = prefs.getString(KEY_ICC_DESC, null),
            customPath = prefs.getString(KEY_ICC_PATH, null),
        )
    }

    fun saveIccConfig(c: IccConfig) {
        prefs.edit()
            .putString(KEY_ICC_MODE, c.mode.name)
            .putString(KEY_ICC_NAME, c.customName)
            .putString(KEY_ICC_DESC, c.customDescription)
            .putString(KEY_ICC_PATH, c.customPath)
            .apply()
    }

    fun importedTags(): HdrTags? {
        val json = prefs.getString(KEY_HDR_TAGS, null) ?: return null
        return runCatching {
            val o = JSONObject(json)
            fun f(k: String): Float? = if (o.has(k) && !o.isNull(k)) o.getDouble(k).toFloat() else null
            HdrTags(
                version = if (o.has("version") && !o.isNull("version")) o.getString("version") else null,
                gainMapMin = f("gainMapMin"),
                gainMapMax = f("gainMapMax"),
                gamma = f("gamma"),
                offsetSdr = f("offsetSdr"),
                offsetHdr = f("offsetHdr"),
                hdrCapacityMin = f("hdrCapacityMin"),
                hdrCapacityMax = f("hdrCapacityMax"),
                baseRenditionIsHdr = if (o.has("baseRenditionIsHdr") && !o.isNull("baseRenditionIsHdr")) o.getBoolean("baseRenditionIsHdr") else null,
            )
        }.getOrNull()
    }

    fun saveImportedTags(tags: HdrTags?, name: String?, enabled: Boolean) {
        val editor = prefs.edit()
        if (tags == null) {
            editor.remove(KEY_HDR_TAGS).remove(KEY_HDR_TAGS_NAME)
        } else {
            val o = JSONObject()
            tags.version?.let { o.put("version", it) }
            tags.gainMapMin?.let { o.put("gainMapMin", it.toDouble()) }
            tags.gainMapMax?.let { o.put("gainMapMax", it.toDouble()) }
            tags.gamma?.let { o.put("gamma", it.toDouble()) }
            tags.offsetSdr?.let { o.put("offsetSdr", it.toDouble()) }
            tags.offsetHdr?.let { o.put("offsetHdr", it.toDouble()) }
            tags.hdrCapacityMin?.let { o.put("hdrCapacityMin", it.toDouble()) }
            tags.hdrCapacityMax?.let { o.put("hdrCapacityMax", it.toDouble()) }
            tags.baseRenditionIsHdr?.let { o.put("baseRenditionIsHdr", it) }
            editor.putString(KEY_HDR_TAGS, o.toString())
            editor.putString(KEY_HDR_TAGS_NAME, name)
        }
        editor.putBoolean(KEY_HDR_TAGS_ENABLED, enabled)
        editor.apply()
    }

    fun importedTagsName(): String? = prefs.getString(KEY_HDR_TAGS_NAME, null)
    fun useImportedTags(): Boolean = prefs.getBoolean(KEY_HDR_TAGS_ENABLED, false)

    private companion object {
        const val KEY_PREFIX = "prefix"
        const val KEY_QUALITY = "quality"
        const val KEY_GAMMA = "gamma"
        const val KEY_BRIGHTNESS = "brightness"
        const val KEY_RATIO = "ratio"
        const val KEY_CONTRAST = "contrast"
        const val KEY_PRESERVE = "preserve_metadata"
        const val KEY_PRESERVE_TIME = "preserve_time"
        const val KEY_PRESERVE_LOCATION = "preserve_location"
        const val KEY_PRESERVE_CAMERA = "preserve_camera"
        const val KEY_ICC_MODE = "icc_mode"
        const val KEY_ICC_NAME = "icc_name"
        const val KEY_ICC_DESC = "icc_desc"
        const val KEY_ICC_PATH = "icc_path"
        const val KEY_HDR_TAGS = "imported_hdr_tags"
        const val KEY_HDR_TAGS_NAME = "imported_hdr_tags_name"
        const val KEY_HDR_TAGS_ENABLED = "imported_hdr_tags_enabled"
    }
}
