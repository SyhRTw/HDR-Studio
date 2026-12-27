package com.hdrstudio.app.image

import android.content.Context
import com.hdrstudio.app.model.IccConfig
import com.hdrstudio.app.model.IccInfo
import com.hdrstudio.app.model.IccMode
import java.io.File

data class ResolvedIcc(
    val bytes: ByteArray?,
    val info: IccInfo?,
    val target: RenderTarget,
    val label: String,
    val didConvertPixels: Boolean,
    val warning: String? = null,
)

object IccProfiles {
    private const val SRGB_ASSET = "icc/sRGB-v2-magic.icc"
    private const val P3_ASSET = "icc/DisplayP3-v2-magic.icc"
    private const val REC2020_ASSET = "icc/Rec2020-v2-magic.icc"

    fun customProfileFile(context: Context): File = File(context.filesDir, "custom_profile.icc")

    fun resolve(context: Context, config: IccConfig): ResolvedIcc {
        return when (config.mode) {
            IccMode.SRGB -> builtIn(context, SRGB_ASSET, "sRGB", RenderTarget.SRGB)
            IccMode.DISPLAY_P3 -> builtIn(context, P3_ASSET, "Display P3", RenderTarget.DISPLAY_P3)
            IccMode.REC2020 -> builtIn(context, REC2020_ASSET, "Rec.2020", RenderTarget.REC2020)
            IccMode.CUSTOM -> {
                val file = config.customPath?.let { File(it) } ?: customProfileFile(context)
                val bytes = if (file.isFile) runCatching { file.readBytes() }.getOrNull() else null
                if (bytes == null || !IccCodec.supportsRgb(bytes)) {
                    ResolvedIcc(
                        bytes = null,
                        info = null,
                        target = RenderTarget.SRGB,
                        label = "sRGB",
                        didConvertPixels = false,
                        warning = "自定义 ICC 不可用，已回退到 sRGB。",
                    )
                } else {
                    ResolvedIcc(
                        bytes = bytes,
                        info = IccCodec.parse(bytes, config.customName ?: "自定义 ICC"),
                        target = RenderTarget.SRGB,
                        label = config.customName?.takeIf { it.isNotBlank() } ?: "自定义 ICC",
                        didConvertPixels = false,
                        warning = "自定义 ICC 仅作为色彩标记写入；像素保持 sRGB 编码，不做 ICC 转换。",
                    )
                }
            }
        }
    }

    private fun builtIn(context: Context, asset: String, label: String, target: RenderTarget): ResolvedIcc {
        val bytes = runCatching { context.assets.open(asset).use { it.readBytes() } }.getOrNull()
        return ResolvedIcc(
            bytes = bytes,
            info = bytes?.let { IccCodec.parse(it, "内置") },
            target = target,
            label = label,
            didConvertPixels = true,
        )
    }

    fun loadBuiltInAssets(context: Context): List<Pair<String, ByteArray>> {
        return listOf(
            "sRGB" to SRGB_ASSET,
            "Display P3" to P3_ASSET,
            "Rec.2020" to REC2020_ASSET,
        ).mapNotNull { (name, asset) ->
            runCatching { name to context.assets.open(asset).use { it.readBytes() } }.getOrNull()
        }
    }

    fun validateCustom(bytes: ByteArray): IccInfo? {
        if (!IccCodec.supportsRgb(bytes)) return null
        return IccCodec.parse(bytes, "自定义 ICC")
    }
}
