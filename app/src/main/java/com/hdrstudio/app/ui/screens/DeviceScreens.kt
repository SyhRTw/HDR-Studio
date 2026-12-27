package com.hdrstudio.app.ui.screens

import android.content.pm.ActivityInfo
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.view.Display
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hdrstudio.app.HdrStudioViewModel
import com.hdrstudio.app.HdrUiState
import com.hdrstudio.app.device.DeviceProbe
import com.hdrstudio.app.model.APP_NAME
import com.hdrstudio.app.model.APP_VERSION
import com.hdrstudio.app.model.HdrDisplaySnapshot
import com.hdrstudio.app.model.HdrSchedulingState
import com.hdrstudio.app.model.hdrTypeLabel
import com.hdrstudio.app.ui.components.GlassCard
import com.hdrstudio.app.ui.components.HdrTopBar
import com.hdrstudio.app.ui.components.IconBubble
import com.hdrstudio.app.ui.components.OutlineButton
import com.hdrstudio.app.ui.components.Pill
import com.hdrstudio.app.ui.components.RoundIconButton
import com.hdrstudio.app.ui.components.ScrollPageContent
import com.hdrstudio.app.ui.components.StatLine
import com.hdrstudio.app.ui.components.ThinDivider
import com.hdrstudio.app.ui.findActivity
import com.hdrstudio.app.ui.theme.Palette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private val hdrTypeDescriptions = listOf(
    Triple("HDR10", Display.HdrCapabilities.HDR_TYPE_HDR10, "静态元数据，10-bit PQ 曲线，最常见的 HDR 基准。"),
    Triple("HLG", Display.HdrCapabilities.HDR_TYPE_HLG, "混合对数伽马，兼顾 SDR 兼容性的广播 HDR 格式。"),
    Triple("Dolby Vision", Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION, "动态元数据，需要内容、解码与显示链路共同支持。"),
    Triple("HDR10+", Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS, "动态元数据，按场景或逐帧优化亮度映射。"),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HdrTypesScreen(state: HdrUiState, vm: HdrStudioViewModel) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val refresh: () -> Unit = {
        activity?.let { vm.refreshWindowState(it.window.colorMode) }
    }
    LaunchedEffect(Unit) { refresh() }
    val profile = state.deviceProfile
    val display = profile?.display

    Column(Modifier.fillMaxSize()) {
        HdrTopBar(
            title = "支持的 HDR 类型",
            subtitle = "来自屏幕公开的 HdrCapabilities 声明",
            onBack = { vm.goBack() },
            actions = {
                RoundIconButton(Icons.Rounded.Refresh, "刷新", refresh)
            },
        )
        ScrollPageContent {
            if (display == null) {
                LoadingCard("正在读取屏幕能力…")
            } else {
                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("本机屏幕", style = MaterialTheme.typography.labelMedium, color = Palette.Muted)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    if (display.isHdrCapable) "支持 HDR" else "不支持 HDR",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Palette.Ink,
                                )
                            }
                            IconBubble(
                                icon = if (display.isHdrCapable) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                                tint = if (display.isHdrCapable) Palette.Mint else Palette.Amber,
                                background = if (display.isHdrCapable) Palette.GreenSoft else Palette.AmberSoft,
                                size = 48.dp,
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        if (display.supportedTypes.isEmpty()) {
                            Text("系统没有向应用声明任何 HDR 类型。", style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                display.supportedTypes.forEach { type ->
                                    Pill(
                                        text = hdrTypeLabel(type),
                                        background = Palette.BlueSoft,
                                        foreground = Palette.Blue,
                                        icon = Icons.Rounded.CheckCircle,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "这表示屏幕允许这些 HDR 传输类型，并不代表当前应用或系统合成器已经进入了 HDR 模式。",
                            style = MaterialTheme.typography.bodySmall,
                            color = Palette.Faint,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("逐项能力", style = MaterialTheme.typography.labelMedium, color = Palette.Muted, modifier = Modifier.padding(start = 6.dp))
                Spacer(Modifier.height(8.dp))
                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
                    Column {
                        hdrTypeDescriptions.forEachIndexed { index, (name, type, description) ->
                            val supported = display.supportedTypes.contains(type)
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconBubble(
                                    icon = if (supported) Icons.Rounded.CheckCircle else Icons.Rounded.Info,
                                    tint = if (supported) Palette.Mint else Palette.Faint,
                                    background = if (supported) Palette.GreenSoft else Palette.Track,
                                    size = 38.dp,
                                )
                                Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
                                    Text(name, style = MaterialTheme.typography.titleMedium, color = if (supported) Palette.Ink else Palette.Muted)
                                    Text(description, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                                }
                                Pill(
                                    text = if (supported) "支持" else "未声明",
                                    background = if (supported) Palette.GreenSoft else Palette.Track,
                                    foreground = if (supported) Palette.Mint else Palette.Muted,
                                )
                            }
                            if (index != hdrTypeDescriptions.lastIndex) ThinDivider()
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                    Column {
                        StatLine("屏幕峰值亮度", if (display.maxLuminance > 0f) "${display.maxLuminance.toInt()} nits" else "未声明")
                        StatLine("平均峰值亮度", if (display.maxAverageLuminance > 0f) "${display.maxAverageLuminance.toInt()} nits" else "未声明")
                        StatLine("最低亮度", if (display.minLuminance > 0f) "${display.minLuminance.toInt()} nits" else "未声明")
                        StatLine("当前显示模式 HDR", display.currentModeHdrTypes.joinToString(" · ").ifBlank { "未声明" })
                        StatLine("支持的颜色模式", display.supportedColorModes.joinToString(" · ") { colorModeLabel(it) }.ifBlank { "未声明" })
                        StatLine("当前分辨率", if (display.currentModeWidth > 0) "${display.currentModeWidth} × ${display.currentModeHeight}" else "未知")
                        StatLine("当前刷新率", if (display.refreshRate > 0f) "${String.format(Locale.US, "%.1f", display.refreshRate)} Hz" else "未知")
                        StatLine("广色域", if (display.wideColorGamut) "支持" else "不支持")
                        if (display.hdrSdrRatioAvailable) {
                            StatLine(
                                "当前 HDR/SDR 比率",
                                display.hdrSdrRatio?.let { "${String.format(Locale.US, "%.2f", it)}×" } ?: "未知",
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    "应用与系统之间的实际 HDR 调度（窗口色彩模式、HDR 合成余量）请到「设置 → HDR 调度检测」验证。",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.Faint,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
fun DeviceInfoScreen(state: HdrUiState, vm: HdrStudioViewModel) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val refresh: () -> Unit = { activity?.let { vm.refreshWindowState(it.window.colorMode) } }
    LaunchedEffect(Unit) { refresh() }
    val profile = state.deviceProfile
    val summary = profile?.summary
    val display = profile?.display

    Column(Modifier.fillMaxSize()) {
        HdrTopBar(
            title = "系统版本与机型",
            subtitle = "当前设备与显示链路的基础信息",
            onBack = { vm.goBack() },
            actions = { RoundIconButton(Icons.Rounded.Refresh, "刷新", refresh) },
        )
        ScrollPageContent {
            if (summary == null) {
                LoadingCard("正在读取设备信息…")
            } else {
                val shape = RoundedCornerShape(28.dp)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .shadow(20.dp, shape, clip = false, ambientColor = Palette.Blue.copy(alpha = 0.24f), spotColor = Palette.Blue.copy(alpha = 0.28f))
                        .clip(shape)
                        .background(Palette.CoolGradient)
                        .padding(20.dp),
                ) {
                    Column {
                        Text("Android ${summary.androidVersion} · API ${summary.sdk}", color = Color.White.copy(alpha = 0.82f), style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(summary.model, color = Color.White, style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.height(4.dp))
                        Text("${summary.manufacturer} · ${summary.device}", color = Color.White.copy(alpha = 0.82f), style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill(
                                text = if (display?.isHdrCapable == true) "HDR 屏幕" else "无 HDR 声明",
                                background = Color.White.copy(alpha = 0.18f),
                                foreground = Color.White,
                            )
                            Pill(
                                text = "HDR Studio $APP_VERSION",
                                background = Color.White.copy(alpha = 0.18f),
                                foreground = Color.White,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                Text("系统", style = MaterialTheme.typography.labelMedium, color = Palette.Muted, modifier = Modifier.padding(start = 6.dp))
                Spacer(Modifier.height(8.dp))
                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                    Column {
                        StatLine("Android 版本", summary.androidVersion)
                        StatLine("API Level", summary.sdk.toString())
                        StatLine("安全补丁", summary.securityPatch ?: "未知")
                        StatLine("构建号", summary.buildId ?: "未知")
                        StatLine("SoC", summary.soc ?: "厂商未公开")
                        StatLine("支持的 ABI", summary.abis)
                        StatLine("制造商", summary.manufacturer)
                        StatLine("设备代号", summary.device)
                    }
                }

                Spacer(Modifier.height(18.dp))
                Text("显示与 HDR", style = MaterialTheme.typography.labelMedium, color = Palette.Muted, modifier = Modifier.padding(start = 6.dp))
                Spacer(Modifier.height(8.dp))
                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                    Column {
                        StatLine("屏幕分辨率", if ((display?.currentModeWidth ?: 0) > 0) "${display?.currentModeWidth} × ${display?.currentModeHeight}" else "未知")
                        StatLine("刷新率", display?.refreshRate?.takeIf { it > 0f }?.let { String.format(Locale.US, "%.1f Hz", it) } ?: "未知")
                        StatLine("支持的 HDR 类型", profile.supportedHdrTypeLabels.joinToString(" · ").ifBlank { "无" })
                        StatLine("屏幕峰值亮度", display?.maxLuminance?.takeIf { it > 0f }?.let { "${it.toInt()} nits" } ?: "未声明")
                        if (display?.hdrSdrRatioAvailable == true) {
                            StatLine(
                                "当前 HDR/SDR 比率",
                                display.hdrSdrRatio?.let { String.format(Locale.US, "%.2f×", it) } ?: "未知",
                                valueColor = if ((display.hdrSdrRatio ?: 1f) > 1.01f) Palette.Mint else Palette.Amber,
                            )
                        }
                        ThinDivider()
                        StatLine("当前窗口色彩模式", DeviceProbe.windowColorModeName(activity?.window?.colorMode ?: display?.windowColorMode ?: ActivityInfo.COLOR_MODE_DEFAULT))
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    "以上信息均来自 Android 公共 API（Build、DisplayManager、Display.HdrCapabilities），不会上传或写入网络。",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.Faint,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
fun HdrCheckScreen(state: HdrUiState, vm: HdrStudioViewModel) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val scope = rememberCoroutineScope()
    var windowMode by remember { mutableIntStateOf(activity?.window?.colorMode ?: ActivityInfo.COLOR_MODE_HDR) }
    var waiting by remember { mutableStateOf(false) }
    val refresh: () -> Unit = {
        activity?.let {
            windowMode = it.window.colorMode
            vm.refreshWindowState(windowMode)
        }
    }

    LaunchedEffect(Unit) {
        refresh()
        vm.ensureHdrTestPattern()
    }
    DisposableEffect(activity) {
        onDispose {
            // The rest of the app benefits from an HDR window when the screen supports it.
            val activityLocal = activity
            if (activityLocal != null) {
                val display = DeviceProbe.display(activityLocal)
                if (display?.isHdr == true && activityLocal.window.colorMode != ActivityInfo.COLOR_MODE_HDR) {
                    runCatching { activityLocal.window.colorMode = ActivityInfo.COLOR_MODE_HDR }
                    vm.refreshWindowState(activityLocal.window.colorMode)
                }
            }
        }
    }

    val toggleWindowMode = {
        val act = activity
        if (act != null) {
            val target = if (act.window.colorMode == ActivityInfo.COLOR_MODE_HDR) {
                ActivityInfo.COLOR_MODE_DEFAULT
            } else {
                ActivityInfo.COLOR_MODE_HDR
            }
            runCatching { act.window.colorMode = target }
            windowMode = target
            waiting = true
            scope.launch {
                delay(700)
                vm.refreshWindowState(act.window.colorMode)
                windowMode = act.window.colorMode
                waiting = false
            }
        }
    }

    val probe = state.hdrProbe
    val profile = state.deviceProfile
    Column(Modifier.fillMaxSize()) {
        HdrTopBar(
            title = "HDR 调度检测",
            subtitle = "检查屏幕、系统合成器和应用窗口之间的 HDR 调度",
            onBack = { vm.goBack() },
            actions = { RoundIconButton(Icons.Rounded.Refresh, "重新检测", refresh) },
        )
        ScrollPageContent {
            if (probe == null) {
                LoadingCard("正在读取 HDR 调度状态…")
            } else {
                val result = probe.result
                val (icon, iconTint, iconBg) = when (result.state) {
                    HdrSchedulingState.ACTIVE -> Triple(Icons.Rounded.CheckCircle, Palette.Mint, Palette.GreenSoft)
                    HdrSchedulingState.NOT_REQUESTED, HdrSchedulingState.NOT_EFFECTIVE -> Triple(Icons.Rounded.Warning, Palette.Amber, Palette.AmberSoft)
                    HdrSchedulingState.UNSUPPORTED -> Triple(Icons.Rounded.Warning, Palette.Red, Palette.RedSoft)
                    HdrSchedulingState.UNKNOWN -> Triple(Icons.Rounded.Info, Palette.Blue, Palette.BlueSoft)
                }
                HdrSideBySideCard(
                    probe = probe,
                    profile = profile,
                    sdr = state.hdrTestSdr,
                    hdr = state.hdrTestPattern,
                )

                Spacer(Modifier.height(16.dp))
                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBubble(icon, iconTint, iconBg, size = 46.dp)
                            Spacer(Modifier.size(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("调度判定", style = MaterialTheme.typography.labelMedium, color = Palette.Muted)
                                Text(result.title, style = MaterialTheme.typography.headlineSmall, color = Palette.Ink)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(result.detail, style = MaterialTheme.typography.bodyMedium, color = Palette.InkSoft)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill(text = "窗口：${DeviceProbe.windowColorModeName(windowMode)}", background = Palette.BlueSoft, foreground = Palette.Blue)
                            if (probe.display.hdrSdrRatioAvailable && probe.display.hdrSdrRatio != null) {
                                Pill(
                                    text = "HDR/SDR ${String.format(Locale.US, "%.2f", probe.display.hdrSdrRatio)}×",
                                    background = if (probe.display.hdrSdrRatio!! > 1.01f) Palette.GreenSoft else Palette.AmberSoft,
                                    foreground = if (probe.display.hdrSdrRatio!! > 1.01f) Palette.Mint else Color(0xFF9A5B00),
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                    Column {
                        Text("测试 HDR 窗口请求", style = MaterialTheme.typography.titleMedium, color = Palette.Ink)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "只改变本应用窗口的色彩模式请求。系统是否响应由屏幕能力、亮度策略与厂商实现决定。",
                            style = MaterialTheme.typography.bodySmall,
                            color = Palette.Muted,
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("当前窗口请求", style = MaterialTheme.typography.labelMedium, color = Palette.Muted)
                                Text(
                                    DeviceProbe.windowColorModeName(windowMode),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Palette.Ink,
                                )
                            }
                            OutlineButton(
                                text = when {
                                    waiting -> "等待系统切换…"
                                    windowMode == ActivityInfo.COLOR_MODE_HDR -> "恢复默认模式"
                                    else -> "申请 HDR 模式"
                                },
                                onClick = toggleWindowMode,
                                enabled = !waiting && activity != null,
                                tint = if (windowMode == ActivityInfo.COLOR_MODE_HDR) Palette.Amber else Palette.Blue,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
                    Column {
                        Text("读取到的调度状态", style = MaterialTheme.typography.titleMedium, color = Palette.Ink, modifier = Modifier.padding(bottom = 4.dp))
                        val d = probe.display
                        StatLine("屏幕 HDR 能力", if (d.isHdrCapable) "支持" else "不支持")
                        StatLine("系统声明的 HDR 类型", (profile?.supportedHdrTypeLabels ?: d.supportedTypes.map(::hdrTypeLabel)).joinToString(" · ").ifBlank { "无" })
                        StatLine("当前显示模式 HDR", d.currentModeHdrTypes.joinToString(" · ").ifBlank { "未声明" })
                        StatLine(
                            "系统回报 HDR/SDR 比率",
                            if (d.hdrSdrRatioAvailable) d.hdrSdrRatio?.let { String.format(Locale.US, "%.2f×", it) } ?: "未知" else "不可读"
                        )
                        StatLine("窗口色彩模式", DeviceProbe.windowColorModeName(probe.windowColorMode))
                        StatLine("屏幕峰值亮度", if (d.maxLuminance > 0f) "${d.maxLuminance.toInt()} nits" else "未声明")
                        StatLine("能否读取实时比率", if (d.hdrSdrRatioAvailable) "可以" else "当前系统不可读")
                        StatLine("Android 版本", "Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}")
                    }
                }

                Spacer(Modifier.height(16.dp))
                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp), corner = 22.dp, elevation = 8.dp) {
                    Column {
                        Text("如何判定", style = MaterialTheme.typography.titleMedium, color = Palette.Ink)
                        Spacer(Modifier.height(8.dp))
                        Bullet("屏幕能力", "系统在 Display.HdrCapabilities 中声明支持的 HDR 类型。")
                        Bullet("窗口请求", "应用窗口设置为 COLOR_MODE_HDR；部分系统会等待窗口中有 HDR 内容才开始切换。")
                        Bullet("调度生效", "Android 14+ 可读取当前显示的 HDR/SDR 比率；大于 1.01× 表示系统已经给了额外亮度余量。")
                        Bullet("系统限制", "省电模式、手动亮度、显示模式或厂商策略都可能让 HDR 暂不生效；此时 Ultra HDR 文件仍能正常生成。")
                    }
                }
                Spacer(Modifier.height(16.dp))
                OutlineButton(
                    text = if (waiting) "等待系统切换…" else "重新检测",
                    onClick = refresh,
                    enabled = !waiting,
                    icon = Icons.Rounded.Refresh,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun Bullet(title: String, text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(18.dp).clip(RoundedCornerShape(6.dp)).background(Palette.BlueSoft), contentAlignment = Alignment.Center) {
            Text("·", color = Palette.Blue, fontWeight = FontWeight.Black, fontSize = 16.sp)
        }
        Spacer(Modifier.size(9.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Palette.Ink)
            Text(text, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
    }
}

@Composable
private fun HdrSideBySideCard(
    probe: com.hdrstudio.app.model.HdrProbeSnapshot,
    profile: com.hdrstudio.app.model.DeviceProfile?,
    sdr: Bitmap?,
    hdr: Bitmap?,
) {
    val d = probe.display
    GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("HDR 显示测试", style = MaterialTheme.typography.titleLarge, color = Palette.Ink)
                    Text(
                        "左 SDR · 右 HDR · 对比白色标签的亮度",
                        style = MaterialTheme.typography.bodySmall,
                        color = Palette.Muted,
                    )
                }
                Pill(
                    text = "HDR/SDR ${if (d.hdrSdrRatioAvailable) d.hdrSdrRatio?.let { String.format(Locale.US, "%.2f×", it) } ?: "未知" else "不可读"}",
                    background = if (d.hdrSdrRatioAvailable && (d.hdrSdrRatio ?: 1f) > 1.01f) Palette.GreenSoft else Palette.AmberSoft,
                    foreground = if (d.hdrSdrRatioAvailable && (d.hdrSdrRatio ?: 1f) > 1.01f) Palette.Mint else Color(0xFF9A5B00),
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                TestPanel(
                    bitmap = sdr,
                    label = "SDR",
                    contentDescription = "SDR 测试面板",
                    modifier = Modifier.weight(1f).height(154.dp),
                )
                TestPanel(
                    bitmap = hdr,
                    label = "HDR",
                    contentDescription = "HDR 测试面板",
                    modifier = Modifier.weight(1f).height(154.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "如果右侧白色文字明显比左侧更亮，说明本机正在为 HDR 内容分配额外亮度；两侧看起来一样，则 HDR 可能未生效。本页通过系统 Gainmap 管线绘制 4× 峰值测试图。",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Muted,
            )
            if (Build.VERSION.SDK_INT < 34) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "当前 Android 版本无法在应用内应用 Gainmap 预览，右侧面板会回退为 SDR；调度结论以系统能力与窗口请求为准。",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF9A5B00),
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                MetricCell(
                    "HDR/SDR 比率",
                    if (d.hdrSdrRatioAvailable) d.hdrSdrRatio?.let { String.format(Locale.US, "%.2f×", it) } ?: "未知" else "不可读",
                    if (d.hdrSdrRatioAvailable && (d.hdrSdrRatio ?: 1f) > 1.01f) Palette.Mint else Palette.Amber,
                    Modifier.weight(1f),
                )
                MetricCell(
                    "屏幕颜色模式",
                    d.supportedColorModes.joinToString(" · ") { colorModeLabel(it) }.ifBlank { "未声明" },
                    Palette.Ink,
                    Modifier.weight(1.1f),
                )
                MetricCell(
                    "HDR 类型",
                    (profile?.supportedHdrTypeLabels ?: d.supportedTypes.map(::hdrTypeLabel)).joinToString(" · ").ifBlank { "无" },
                    Palette.Blue,
                    Modifier.weight(1.2f),
                )
            }
        }
    }
}

@Composable
private fun TestPanel(
    bitmap: Bitmap?,
    label: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF0A1425)),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
        } else {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
        }
        Pill(
            text = label,
            background = Color.Black.copy(alpha = 0.42f),
            foreground = Color.White,
            modifier = Modifier.align(Alignment.TopStart).padding(7.dp),
        )
    }
}

@Composable
private fun MetricCell(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            color = color,
            fontWeight = FontWeight.Bold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = Palette.Faint,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

private fun colorModeLabel(mode: Int): String = when (mode) {
    ActivityInfo.COLOR_MODE_DEFAULT -> "默认"
    ActivityInfo.COLOR_MODE_WIDE_COLOR_GAMUT -> "广色域"
    ActivityInfo.COLOR_MODE_HDR -> "HDR"
    else -> "其他"
}

@Composable
private fun LoadingCard(text: String) {
    GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(24.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = Palette.Blue, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
            Spacer(Modifier.height(12.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
        }
    }
}
