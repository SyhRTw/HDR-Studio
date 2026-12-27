package com.hdrstudio.app.device

import android.app.ActivityManager
import android.content.Context
import android.content.pm.ActivityInfo
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import com.hdrstudio.app.model.DeviceProfile
import com.hdrstudio.app.model.DeviceSummary
import com.hdrstudio.app.model.HdrDisplaySnapshot
import com.hdrstudio.app.model.HdrProbeSnapshot
import com.hdrstudio.app.model.HdrSchedulingResult
import com.hdrstudio.app.model.HdrSchedulingState
import com.hdrstudio.app.model.hdrTypeLabel
import java.util.Locale

object DeviceProbe {
    fun deviceSummary(): DeviceSummary {
        val soc = if (Build.VERSION.SDK_INT >= 31) runCatching { Build.SOC_MODEL }.getOrNull() else null
        return DeviceSummary(
            model = Build.MODEL?.takeIf { it.isNotBlank() } ?: "未知机型",
            manufacturer = Build.MANUFACTURER?.takeIf { it.isNotBlank() } ?: "未知厂商",
            device = Build.DEVICE ?: "-",
            androidVersion = Build.VERSION.RELEASE ?: "-",
            sdk = Build.VERSION.SDK_INT,
            securityPatch = Build.VERSION.SECURITY_PATCH?.takeIf { it.isNotBlank() },
            buildId = Build.ID?.takeIf { it.isNotBlank() },
            soc = soc?.takeIf { it.isNotBlank() },
            abis = Build.SUPPORTED_ABIS?.joinToString(", ") ?: "-",
        )
    }

    fun display(context: Context): Display? =
        context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)

    fun displaySnapshot(context: Context, windowColorMode: Int): HdrDisplaySnapshot {
        val display = display(context) ?: return HdrDisplaySnapshot(windowColorMode = windowColorMode)
        val caps = runCatching { display.hdrCapabilities }.getOrNull()
        val supported = caps?.supportedHdrTypes?.toList() ?: emptyList()
        val currentMode = runCatching { display.mode }.getOrNull()
        val modeHdr = if (Build.VERSION.SDK_INT >= 34) {
            runCatching { currentMode?.supportedHdrTypes?.toList() ?: emptyList() }.getOrDefault(emptyList())
        } else emptyList()
        var ratio: Float? = null
        var ratioAvailable = false
        if (Build.VERSION.SDK_INT >= 34) {
            ratioAvailable = runCatching { display.isHdrSdrRatioAvailable }.getOrDefault(false)
            if (ratioAvailable) ratio = runCatching { display.hdrSdrRatio }.getOrNull()
        }
        val wide = runCatching { display.isWideColorGamut }.getOrDefault(false)
        val hdrCapable = runCatching { display.isHdr }.getOrDefault(supported.isNotEmpty())
        val colorModes = buildList {
            add(ActivityInfo.COLOR_MODE_DEFAULT)
            if (wide) add(ActivityInfo.COLOR_MODE_WIDE_COLOR_GAMUT)
            if (hdrCapable) add(ActivityInfo.COLOR_MODE_HDR)
        }
        return HdrDisplaySnapshot(
            supportedTypes = supported,
            currentModeHdrTypes = modeHdr,
            supportedColorModes = colorModes,
            maxLuminance = caps?.desiredMaxLuminance ?: 0f,
            maxAverageLuminance = caps?.desiredMaxAverageLuminance ?: 0f,
            minLuminance = caps?.desiredMinLuminance ?: 0f,
            isHdrCapable = hdrCapable,
            hdrSdrRatio = ratio,
            hdrSdrRatioAvailable = ratioAvailable,
            wideColorGamut = wide,
            preferredColorSpaceName = runCatching { display.preferredWideGamutColorSpace?.name }.getOrNull(),
            screenWidth = currentMode?.physicalWidth ?: 0,
            screenHeight = currentMode?.physicalHeight ?: 0,
            refreshRate = currentMode?.refreshRate ?: runCatching { display.refreshRate }.getOrDefault(0f),
            currentModeWidth = currentMode?.physicalWidth ?: 0,
            currentModeHeight = currentMode?.physicalHeight ?: 0,
            windowColorMode = windowColorMode,
        )
    }

    fun windowColorModeName(mode: Int): String = when (mode) {
        ActivityInfo.COLOR_MODE_DEFAULT -> "默认"
        ActivityInfo.COLOR_MODE_WIDE_COLOR_GAMUT -> "广色域"
        ActivityInfo.COLOR_MODE_HDR -> "HDR"
        else -> "未知 ($mode)"
    }

    fun evaluate(display: HdrDisplaySnapshot, windowColorMode: Int): HdrSchedulingResult {
        val requestedHdr = windowColorMode == ActivityInfo.COLOR_MODE_HDR
        if (!display.isHdrCapable || display.supportedTypes.isEmpty()) {
            return HdrSchedulingResult(
                HdrSchedulingState.UNSUPPORTED,
                "屏幕不支持 HDR",
                "系统没有向应用声明任何 HDR 类型；图片仍可生成 Ultra HDR 文件，但当前屏幕只能显示 SDR 基础图。",
            )
        }
        if (!requestedHdr) {
            return HdrSchedulingResult(
                HdrSchedulingState.NOT_REQUESTED,
                "应用窗口未请求 HDR",
                "当前窗口色彩模式为「${windowColorModeName(windowColorMode)}」。切换为 HDR 请求后再检测系统是否给出额外亮度余量。",
            )
        }
        val ratio = display.hdrSdrRatio
        if (display.hdrSdrRatioAvailable && ratio != null) {
            return if (ratio > 1.01f) {
                HdrSchedulingResult(
                    HdrSchedulingState.ACTIVE,
                    "HDR 调度已生效",
                    "应用窗口已请求 HDR，系统当前回报 HDR/SDR 比率 ${formatRatio(ratio)}。这表示合成器已经为 HDR 内容安排了额外亮度余量。",
                )
            } else {
                HdrSchedulingResult(
                    HdrSchedulingState.NOT_EFFECTIVE,
                    "HDR 尚未生效",
                    "窗口已请求 HDR，但系统回报的 HDR/SDR 比率为 ${formatRatio(ratio)}。可能原因：当前屏幕亮度/省电策略限制了 HDR、当前显示模式不支持 HDR，或系统尚未为这个窗口切换合成模式。",
                )
            }
        }
        return HdrSchedulingResult(
            HdrSchedulingState.UNKNOWN,
            "无法确认调度效果",
            "屏幕支持 HDR，窗口也已请求 HDR；但当前 Android 版本不提供实时 HDR/SDR 比率，无法从第三方应用确认系统最终是否切换了合成模式。",
        )
    }

    fun probe(context: Context, windowColorMode: Int): HdrProbeSnapshot {
        val snapshot = displaySnapshot(context, windowColorMode)
        return HdrProbeSnapshot(
            display = snapshot,
            windowColorMode = windowColorMode,
            windowColorModeName = windowColorModeName(windowColorMode),
            result = evaluate(snapshot, windowColorMode),
        )
    }

    fun profile(context: Context, windowColorMode: Int): DeviceProfile {
        val snapshot = displaySnapshot(context, windowColorMode)
        return DeviceProfile(
            summary = deviceSummary(),
            display = snapshot,
            supportedHdrTypeLabels = snapshot.supportedTypes.map(::hdrTypeLabel),
        )
    }

    private fun formatRatio(v: Float): String = String.format(Locale.US, "%.2f×", v)
}
