package com.hdrstudio.app.ui.screens

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hdrstudio.app.HdrStudioViewModel
import com.hdrstudio.app.HdrUiState
import com.hdrstudio.app.model.HdrTagSource
import com.hdrstudio.app.model.MainTab
import com.hdrstudio.app.model.SubScreen
import com.hdrstudio.app.ui.components.GlassCard
import com.hdrstudio.app.ui.components.GradientButton
import com.hdrstudio.app.ui.components.HdrTopBar
import com.hdrstudio.app.ui.components.Pill
import com.hdrstudio.app.ui.components.StatLine
import com.hdrstudio.app.ui.components.ThinDivider
import com.hdrstudio.app.ui.theme.Palette
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun CompareScreen(state: HdrUiState, vm: HdrStudioViewModel) {
    val summary = state.sourceSummary
    val tags = state.activeTags
    val ratio = tags?.maxDisplayRatio ?: state.params.sdrHdrRatio
    val contentRatio = tags?.maxContentRatio ?: ratio

    Column(Modifier.fillMaxSize()) {
        HdrTopBar(
            title = "SDR / HDR 对比",
            subtitle = "左：标准 SDR 基础图 · 右：带增益图的 HDR 版本",
            onBack = { vm.goBack() },
        )
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 18.dp, end = 18.dp, bottom = 28.dp),
        ) {
            if (summary == null) {
                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(24.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = Palette.Blue, modifier = Modifier.size(34.dp))
                        Spacer(Modifier.height(12.dp))
                        Text("还没有可对比的图片", style = MaterialTheme.typography.titleLarge, color = Palette.Ink)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "先在「修改」页选择一张 SDR 图片，这里会并排展示 SDR 与 HDR，并显示最高亮度比。",
                            style = MaterialTheme.typography.bodySmall,
                            color = Palette.Muted,
                        )
                        Spacer(Modifier.height(18.dp))
                        GradientButton(
                            text = "去选择图片",
                            onClick = { vm.selectTab(MainTab.EDIT) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                return@Column
            }

            // Hero ratio card
            val shape = RoundedCornerShape(28.dp)
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(Palette.HeroGradient)
                    .padding(22.dp),
            ) {
                Column {
                    Text("当前图片最高亮度比", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            "${(ratio * 100f).roundToInt()}%",
                            color = Color.White,
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.Black,
                        )
                        Spacer(Modifier.size(10.dp))
                        Column(Modifier.padding(bottom = 7.dp)) {
                            Text("HDR / SDR", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall)
                            Text(
                                "${String.format(Locale.US, "%.2f", ratio)}×",
                                color = Color.White,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (tags?.hdrCapacityMin != null && tags.hdrCapacityMin > 0f) {
                            "在屏幕提供 ${String.format(Locale.US, "%.2f", tags.minDisplayRatio)}× 以上亮度余量时开始应用增益图。"
                        } else {
                            "SDR 图片保持基准亮度，高光通过 Ultra HDR 增益图最多提亮到 ${String.format(Locale.US, "%.2f", ratio)}×。"
                        },
                        color = Color.White.copy(alpha = 0.82f),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))

            // Side by side
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ComparePanel(
                    title = "SDR",
                    subtitle = "标准动态范围",
                    badge = "基准图",
                    badgeColor = Palette.InkSoft,
                    bitmap = state.previewSdr,
                    isHdr = false,
                    modifier = Modifier.weight(1f),
                )
                ComparePanel(
                    title = "HDR",
                    subtitle = "增益图版本",
                    badge = "${(ratio * 100f).roundToInt()}%",
                    badgeColor = Palette.Blue,
                    bitmap = state.previewHdr,
                    isHdr = true,
                    modifier = Modifier.weight(1f),
                )
            }
            if (state.previewSdr == null) {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Palette.Blue)
                    Spacer(Modifier.size(8.dp))
                    Text("正在生成对比预览…", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "HDR 面板在 HDR 屏幕与 Android 14+ 上通过系统 Gainmap 管线呈现真实高光；其他环境会回退到 SDR 基础图，但导出的 Ultra HDR 文件不受影响。",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Faint,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(16.dp))

            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)) {
                Column {
                    StatLine("SDR / HDR 亮度比", "${String.format(Locale.US, "%.2f", ratio)}×")
                    ThinDivider()
                    StatLine("最高亮度比例", "${(ratio * 100f).roundToInt()}%", valueColor = Palette.Blue)
                    StatLine("增益图内容峰值", "${String.format(Locale.US, "%.2f", contentRatio)}×")
                    StatLine("SDR 尺寸", "${summary.width} × ${summary.height} px")
                    StatLine("导出尺寸", "${summary.exportWidth} × ${summary.exportHeight} px")
                    StatLine("HDR 标签来源", if (state.activeSource == HdrTagSource.IMPORTED) "导入的 HDR 标签" else "参数滑块生成")
                    ThinDivider()
                    val hdrProbe = state.hdrProbe
                    if (hdrProbe?.display?.hdrSdrRatioAvailable == true && hdrProbe.display.hdrSdrRatio != null) {
                        StatLine(
                            "系统当前 HDR/SDR 比率",
                            "${String.format(Locale.US, "%.2f", hdrProbe.display.hdrSdrRatio)}×",
                            valueColor = if (hdrProbe.display.hdrSdrRatio!! > 1.01f) Palette.Mint else Palette.Amber,
                        )
                    } else {
                        StatLine("系统当前 HDR/SDR 比率", "系统未提供", valueColor = Palette.Muted)
                    }
                    StatLine(
                        "屏幕 HDR 能力",
                        if (state.deviceProfile?.display?.isHdrCapable == true) "支持 ${state.deviceProfile.supportedHdrTypeLabels.joinToString(" / ")}" else "不支持或未读取",
                        valueColor = if (state.deviceProfile?.display?.isHdrCapable == true) Palette.Mint else Palette.Muted,
                    )
                    StatLine("增益图 Gamma (标签)", String.format(Locale.US, "%.2f", tags?.gamma ?: 1f))
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill(
                    text = if (Build.VERSION.SDK_INT >= 34) "系统 Gainmap API 可用" else "Android 14 以下仅支持 SDR 预览",
                    background = if (Build.VERSION.SDK_INT >= 34) Palette.GreenSoft else Palette.AmberSoft,
                    foreground = if (Build.VERSION.SDK_INT >= 34) Palette.Mint else Color(0xFF9A5B00),
                    icon = if (Build.VERSION.SDK_INT >= 34) Icons.Rounded.CheckCircle else Icons.Rounded.Info,
                )
            }
            Spacer(Modifier.height(10.dp))
            GradientButton(
                text = "去检测系统 HDR 调度",
                onClick = { vm.openSubScreen(SubScreen.HDR_CHECK) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ComparePanel(
    title: String,
    subtitle: String,
    badge: String,
    badgeColor: Color,
    bitmap: android.graphics.Bitmap?,
    isHdr: Boolean,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier
            .clip(shape)
            .background(Color.White.copy(alpha = 0.9f))
            .padding(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isHdr) Palette.Blue else Palette.Ink,
                    fontWeight = FontWeight.Bold,
                )
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = Palette.Muted)
            }
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(badgeColor.copy(alpha = if (isHdr) 0.12f else 0.08f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(badge, style = MaterialTheme.typography.labelSmall, color = badgeColor, fontWeight = FontWeight.Bold)
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(240.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.verticalGradient(
                        if (isHdr) listOf(Color(0xFF071A33), Color(0xFF0B2E55))
                        else listOf(Color(0xFF102033), Color(0xFF1C2C42))
                    )
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = if (isHdr) "HDR 版本" else "SDR 版本",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            } else {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
            }
            if (isHdr) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(70.dp)
                        .align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f)))),
                )
                Text(
                    "HDR",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.2.sp,
                    modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
                )
            }
        }
    }
}
